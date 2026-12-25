package com.jieyahe.app;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * 「最近删除」：删掉的东西先搬进 Download/启封/.最近删除，30 天后自动彻底删除。
 * 同一个存储里搬动只是改个路径，瞬间完成、不多占空间。不依赖安卓，可以在电脑上测试。
 *
 * 结构：.最近删除/<删除时间>_<序号>/
 *          .origin   第一行原来的完整路径，第二行删除时间（毫秒）
 *          <原文件或文件夹>
 */
final class Trash {

    static final long KEEP_MS = 30L * 24 * 60 * 60 * 1000;

    final File dir;
    private static int seq;

    Trash(File dir) {
        this.dir = dir;
    }

    static final class Item {
        final File holder, file;
        final String origin;
        final long time;

        Item(File holder, File file, String origin, long time) {
            this.holder = holder;
            this.file = file;
            this.origin = origin;
            this.time = time;
        }

        int daysLeft(long now) {
            long left = time + KEEP_MS - now;
            return (int) Math.min(30, Math.max(0, (left + 86_399_999L) / 86_400_000L));
        }
    }

    /** f 就是回收站，或者回收站在 f 里面：这种只能彻底删除。 */
    boolean cannotHold(File f) {
        return FileOps.isInside(dir, f) || FileOps.isInside(f, dir);
    }

    /** 放进回收站，返回它在回收站里的位置。 */
    File put(File f, long now, Archives.Progress p) throws IOException {
        if (cannotHold(f)) throw new IOException(L.t("这个不能放进最近删除"));
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(L.t("建不了「最近删除」文件夹"));
        File nomedia = new File(dir, ".nomedia");   // 别让相册把回收站里的照片显示出来
        if (!nomedia.exists()) nomedia.createNewFile();
        File holder;
        synchronized (Trash.class) {
            do {
                holder = new File(dir, now + "_" + (seq++));
            } while (holder.exists());
        }
        if (!holder.mkdirs()) throw new IOException(L.t("建不了「最近删除」文件夹"));
        try (OutputStream o = new FileOutputStream(new File(holder, ".origin"))) {
            o.write((f.getAbsolutePath() + "\n" + now + "\n").getBytes(StandardCharsets.UTF_8));
        }
        try {
            return FileOps.move(f, holder, p);
        } catch (IOException | RuntimeException e) {
            FileOps.deleteRecursive(holder);
            throw e;
        }
    }

    List<Item> list() {
        List<Item> out = new ArrayList<>();
        File[] hs = dir.listFiles();
        if (hs == null) return out;
        for (File h : hs) {
            if (!h.isDirectory()) continue;
            Item it = read(h);
            if (it != null) out.add(it);
            else dropEmpty(h);
        }
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    /**
     * 清掉空记录。刚建好的可能正有文件在搬进来，先不动；
     * 而且只删空文件夹，里面万一有东西就删不掉，绝不会带走用户的文件。
     */
    private static void dropEmpty(File h) {
        if (System.currentTimeMillis() - h.lastModified() < 10 * 60_000) return;
        String[] kids = h.list();
        if (kids == null || kids.length > 1 || (kids.length == 1 && !kids[0].equals(".origin"))) return;
        new File(h, ".origin").delete();
        h.delete();
    }

    private static Item read(File h) {
        File file = null;
        File[] kids = h.listFiles();
        if (kids != null) for (File k : kids) if (!k.getName().equals(".origin")) file = k;
        if (file == null) return null;
        String origin = null;
        long time = h.lastModified();
        try {
            String[] lines = new String(Files.readAllBytes(new File(h, ".origin").toPath()), StandardCharsets.UTF_8).split("\n");
            if (lines.length > 0 && !lines[0].isEmpty()) origin = lines[0];
            if (lines.length > 1) time = Long.parseLong(lines[1].trim());
        } catch (Exception ignored) {
        }
        if (origin == null) origin = file.getName();
        return new Item(h, file, origin, time);
    }

    /** 放回原来的地方（原文件夹没了就重新建；重名就自动改名）。返回放回后的文件。 */
    File restore(Item it, Archives.Progress p) throws IOException {
        File parent = new File(it.origin).getParentFile();
        if (parent == null) throw new IOException(L.t("不知道原来在哪"));
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException(L.t("原来的文件夹建不回来了：") + parent.getName());
        File back = FileOps.move(it.file, parent, p);
        FileOps.deleteRecursive(it.holder);
        return back;
    }

    void purge(Item it) {
        FileOps.deleteRecursive(it.holder);
    }

    /** 清掉超过 30 天的，返回清了几项。 */
    int purgeExpired(long now) {
        int n = 0;
        for (Item it : list()) {
            if (now - it.time >= KEEP_MS) {
                purge(it);
                n++;
            }
        }
        return n;
    }
}

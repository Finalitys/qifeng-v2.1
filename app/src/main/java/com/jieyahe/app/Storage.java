package com.jieyahe.app;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 整理空间：找最大的文件、找内容完全一样的文件。不依赖安卓，桌面也能测。
 *
 * 不进隐藏文件夹（名字以 . 开头，包括「最近删除」）、不跟快捷方式；
 * 根目录的 Android 文件夹只看 Android/media（data、obb 是各 App 私有的，系统也不让读）。
 */
final class Storage {

    private Storage() {}

    static final int MAX_DEPTH = 24;
    static final int MAX_FILES = 400_000;

    static final class F {
        final File f;
        final long size, time;

        F(File f, long size, long time) {
            this.f = f;
            this.size = size;
            this.time = time;
        }
    }

    /** 走遍 root 下的普通文件。 */
    static void walk(File root, BooleanSupplier cancelled, Consumer<F> out) {
        Set<String> seen = new HashSet<>();
        seen.add(canon(root));
        int[] count = {0};
        walk(root, root, 0, seen, count, cancelled, out);
    }

    private static void walk(File root, File dir, int depth, Set<String> seen, int[] count,
                             BooleanSupplier cancelled, Consumer<F> out) {
        if (depth > MAX_DEPTH || count[0] >= MAX_FILES || cancelled.getAsBoolean()) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (count[0] >= MAX_FILES || cancelled.getAsBoolean()) return;
            String n = f.getName();
            if (n.startsWith(".")) continue;
            BasicFileAttributes a;
            try {
                a = Files.readAttributes(f.toPath(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            } catch (IOException | RuntimeException e) {
                continue;
            }
            if (a.isSymbolicLink()) continue;
            if (a.isDirectory()) {
                if (depth == 0 && n.equalsIgnoreCase("Android")) {     // 只看 Android/media
                    File media = new File(f, "media");
                    if (media.isDirectory() && seen.add(canon(media))) walk(root, media, depth + 2, seen, count, cancelled, out);
                    continue;
                }
                if (seen.add(canon(f))) walk(root, f, depth + 1, seen, count, cancelled, out);
            } else if (a.isRegularFile()) {
                count[0]++;
                out.accept(new F(f, a.size(), a.lastModifiedTime().toMillis()));
            }
        }
    }

    private static String canon(File f) {
        try {
            return f.getCanonicalPath().toLowerCase(Locale.ROOT);
        } catch (IOException e) {
            return f.getAbsolutePath().toLowerCase(Locale.ROOT);
        }
    }

    // ---------- 大文件 ----------

    /** 最大的 n 个文件，从大到小。 */
    static List<F> largest(File root, int n, BooleanSupplier cancelled) {
        PriorityQueue<F> heap = new PriorityQueue<>((a, b) -> Long.compare(a.size, b.size));
        walk(root, cancelled, x -> {
            if (x.size <= 0) return;
            if (heap.size() < n) heap.add(x);
            else if (x.size > heap.peek().size) {
                heap.poll();
                heap.add(x);
            }
        });
        List<F> out = new ArrayList<>(heap);
        out.sort((a, b) -> Long.compare(b.size, a.size));
        return out;
    }

    static long bytes(List<F> l) {
        long s = 0;
        for (F x : l) s += x.size;
        return s;
    }

    // ---------- 重复文件 ----------

    interface Step {
        /** phase 0：正在列文件（done = 已找到的文件数）；phase 1：正在比对（done / total 个文件）。 */
        void on(int phase, long done, long total);
    }

    /**
     * 内容完全一样的文件分组（每组至少 2 个），按能省出的空间从大到小。
     * 先按大小分，再比开头和结尾各 64 KB，最后算整个文件的 SHA-256 确认。取消时返回 null。
     */
    static List<List<F>> duplicates(File root, long minSize, BooleanSupplier cancelled, Step step) {
        Map<Long, List<F>> bySize = new HashMap<>();
        long[] found = {0};
        walk(root, cancelled, x -> {
            if (x.size < minSize) return;
            bySize.computeIfAbsent(x.size, k -> new ArrayList<>(2)).add(x);
            if (++found[0] % 500 == 0) step.on(0, found[0], 0);
        });
        if (cancelled.getAsBoolean()) return null;

        List<List<F>> sameSize = new ArrayList<>();
        long total = 0;
        for (List<F> g : bySize.values()) {
            if (g.size() > 1) {
                sameSize.add(g);
                total += g.size();
            }
        }
        long done = 0;
        List<List<F>> out = new ArrayList<>();
        for (List<F> g : sameSize) {
            if (cancelled.getAsBoolean()) return null;
            Map<String, List<F>> byQuick = new HashMap<>();
            for (F x : g) {
                String h = quickHash(x);
                done++;
                step.on(1, done, total);
                if (h != null) byQuick.computeIfAbsent(h, k -> new ArrayList<>(2)).add(x);
            }
            for (List<F> q : byQuick.values()) {
                if (q.size() < 2) continue;
                // 128 KB 以内的文件，快速比对（开头 + 结尾）已经比了整个文件
                if (q.get(0).size <= 2 * QUICK) {
                    out.add(q);
                    continue;
                }
                Map<String, List<F>> byFull = new HashMap<>();
                for (F x : q) {
                    if (cancelled.getAsBoolean()) return null;
                    String h = fullHash(x, cancelled);
                    if (h != null) byFull.computeIfAbsent(h, k -> new ArrayList<>(2)).add(x);
                }
                for (List<F> fg : byFull.values()) if (fg.size() > 1) out.add(fg);
            }
        }
        for (List<F> g : out) g.sort((a, b) -> a.time != b.time ? Long.compare(a.time, b.time)
                : Integer.compare(a.f.getPath().length(), b.f.getPath().length()));
        out.sort((a, b) -> Long.compare(wasted(b), wasted(a)));
        return out;
    }

    /** 扫描之后又改过、删掉或挪走的不再算：内容可能已经不一样了，不能当重复的清理。 */
    static List<List<F>> current(List<List<F>> groups) {
        List<List<F>> out = new ArrayList<>();
        for (List<F> g : groups) {
            List<F> k = new ArrayList<>();
            for (F x : g) if (unchanged(x)) k.add(x);
            if (k.size() > 1) out.add(k);
        }
        return out;
    }

    private static boolean unchanged(F x) {
        try {
            BasicFileAttributes a = Files.readAttributes(x.f.toPath(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return a.isRegularFile() && a.size() == x.size && a.lastModifiedTime().toMillis() == x.time;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** 每组留第一份（最早的），其余的。 */
    static List<File> extras(List<List<F>> groups) {
        List<File> out = new ArrayList<>();
        for (List<F> g : groups) for (F x : g.subList(1, g.size())) out.add(x.f);
        return out;
    }

    /** 一组里多出来的空间（只留一份时能省下的）。 */
    static long wasted(List<F> g) {
        return g.isEmpty() ? 0 : g.get(0).size * (g.size() - 1);
    }

    static long wastedAll(List<List<F>> groups) {
        long s = 0;
        for (List<F> g : groups) s += wasted(g);
        return s;
    }

    private static final int QUICK = 64 * 1024;

    private static String quickHash(F x) {
        try (RandomAccessFile r = new RandomAccessFile(x.f, "r")) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[QUICK];
            int n = readFully(r, buf, (int) Math.min(QUICK, x.size));
            md.update(buf, 0, n);
            if (x.size > QUICK) {
                long tailStart = Math.max(QUICK, x.size - QUICK);
                r.seek(tailStart);
                n = readFully(r, buf, (int) (x.size - tailStart));
                md.update(buf, 0, n);
            }
            return hex(md.digest());
        } catch (Exception e) {
            return null;
        }
    }

    private static int readFully(RandomAccessFile r, byte[] buf, int len) throws IOException {
        int off = 0;
        while (off < len) {
            int n = r.read(buf, off, len - off);
            if (n < 0) break;
            off += n;
        }
        return off;
    }

    private static String fullHash(F x, BooleanSupplier cancelled) {
        try (InputStream in = Files.newInputStream(x.f.toPath())) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[256 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancelled.getAsBoolean()) return null;
                md.update(buf, 0, n);
            }
            return hex(md.digest());
        } catch (Exception e) {
            return null;
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x));
        return s.toString();
    }
}

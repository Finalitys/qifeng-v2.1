package com.jieyahe.app;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 批量解压：一个接一个解，每个压缩包放进自己的新文件夹。
 * 一个出问题不影响后面的；没解成的不留半截文件夹。不依赖安卓，可以在电脑上测试。
 */
final class Batch {

    private Batch() {}

    enum State {
        WAITING,         // 还没轮到（前面取消或空间不够时，后面的就停在这）
        OK,
        NEED_PASSWORD,
        WRONG_PASSWORD,
        SUSPICIOUS,      // 大小离谱，可能是压缩炸弹：批量时不解，要解就单独打开它确认
        NO_SPACE,
        FAILED,
        CANCELLED
    }

    static final class Job {
        final File file;     // 压缩包（分卷的是第一卷）
        final File root;     // 解压到这里面的一个新文件夹
        State state = State.WAITING;
        Throwable error;     // FAILED 时的原因
        File out;            // OK 时解到了哪
        int files;

        Job(File file, File root) {
            this.file = file;
            this.root = root;
        }
    }

    interface Space {
        long free(File dir);
    }

    interface Listener {
        /** 开始第 index 个（从 0 数）；total 是解压后的大小，-1 表示不知道。 */
        void onJob(int index, Job job, long total);

        /** 开始往 out 里解（true），以及解完或清理完了（false）。 */
        default void onFolder(File out, boolean working) {}
    }

    /** 从选中的文件里挑出压缩包；同一套分卷选了好几卷也只算一个。顺序不变。 */
    static List<File> plan(List<File> picked) {
        Map<String, File> m = new LinkedHashMap<>();
        for (File f : picked) {
            if (!f.isFile() || !Archives.isArchiveName(f.getName())) continue;
            File first = Archives.firstVolume(f);
            m.putIfAbsent(first.getAbsolutePath(), first);
        }
        return new ArrayList<>(m.values());
    }

    static void run(List<Job> jobs, char[] pw, Space space, Archives.Progress p, Listener on) {
        for (int i = 0; i < jobs.size(); i++) {
            Job j = jobs.get(i);
            if (p.cancelled()) {
                j.state = State.CANCELLED;
                return;
            }
            one(i, j, pw, space, p, on);
            if (j.state == State.CANCELLED) return;
            // 解到一半空间快满了：后面的也别试了，免得把手机塞满
            if (j.state == State.NO_SPACE && j.error != null) return;
        }
    }

    private static void one(int index, Job j, char[] pw, Space space, Archives.Progress p, Listener on) {
        final boolean[] low = {false};
        File out = null;
        try {
            String name = j.file.getName();
            Archives.Kind k = Archives.detect(j.file, name);
            if (k == Archives.Kind.UNKNOWN) {
                throw new Archives.FriendlyException(L.t("这不是能解开的压缩包。\n目前支持：zip、7z、rar、tar、gz、bz2、xz。"));
            }
            long total = 0;
            try (Archives.Engine e = Archives.open(j.file, name, k, copy(pw))) {
                for (Archives.Item it : e.list()) {
                    if (it.encrypted && pw == null) throw new Archives.NeedPasswordException(false);
                    if (it.dir || total < 0) continue;
                    total = it.size < 0 ? -1 : total + it.size;
                }
            }
            long packed = Archives.isSplitName(name) ? -1 : j.file.length();
            if (total >= MainActivity.BOMB_MIN && packed > 0 && total / packed >= MainActivity.BOMB_RATIO) {
                j.state = State.SUSPICIOUS;
                return;
            }
            if (!j.root.isDirectory() && !j.root.mkdirs()) {
                throw new Archives.FriendlyException(L.t("建不了文件夹：") + j.root.getName());
            }
            long free = space.free(j.root);
            if (total > 0 && free > 0 && total > free - MainActivity.KEEP_FREE) {
                j.state = State.NO_SPACE;     // 这个放不下，后面小一点的还能试
                return;
            }
            on.onJob(index, j, total);
            out = MainActivity.uniqueDir(j.root, Archives.baseName(name));
            on.onFolder(out, true);
            if (!out.mkdirs()) throw new Archives.FriendlyException(L.t("建不了文件夹：") + out.getName());
            final int[] count = {0};
            final long[] since = {0};
            Archives.Progress mine = new Archives.Progress() {
                @Override
                public boolean cancelled() {
                    return low[0] || p.cancelled();
                }

                @Override
                public void onFile(String n) {
                    count[0]++;
                    p.onFile(n);
                }

                @Override
                public void onBytes(long n) {
                    since[0] += n;
                    if (since[0] >= 32L * 1024 * 1024) {   // 每写 32 MB 看一眼剩余空间
                        since[0] = 0;
                        long left = space.free(j.root);
                        if (left > 0 && left < MainActivity.KEEP_FREE) low[0] = true;
                    }
                    p.onBytes(n);
                }
            };
            try (Archives.Engine e = Archives.open(j.file, name, k, copy(pw))) {
                e.extract(out, mine);
            }
            j.files = count[0];
            j.out = out;
            j.state = State.OK;
        } catch (Archives.NeedPasswordException ne) {
            FileOps.deleteRecursive(out);
            j.state = pw == null ? State.NEED_PASSWORD : State.WRONG_PASSWORD;
        } catch (Throwable t) {
            FileOps.deleteRecursive(out);
            if (low[0] || Archives.isNoSpace(t)) {
                j.error = t;
                j.state = State.NO_SPACE;
            } else if (Archives.findCancel(t) != null) {
                j.state = State.CANCELLED;
            } else {
                j.error = t;
                j.state = State.FAILED;
            }
        } finally {
            if (out != null) on.onFolder(out, false);
        }
    }

    private static char[] copy(char[] pw) {
        return pw == null ? null : pw.clone();
    }
}

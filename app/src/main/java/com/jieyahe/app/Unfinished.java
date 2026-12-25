package com.jieyahe.app;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 记下正在往哪个文件夹解压，解完（或清理完）就划掉。
 * 下次打开时还没划掉的，就是上次被系统强行关掉、没电时留下的半截文件夹。
 * 只存在 App 自己的文件夹里，平时是空的。这里只负责记，从不删有内容的文件夹。
 */
final class Unfinished {

    /** 这次启动后正在解的，不算残留。只在内存里，进程没了就没了。 */
    static final Set<String> ACTIVE = new HashSet<>();

    private final File log;

    Unfinished(File log) {
        this.log = log;
    }

    void begin(File dir) {
        synchronized (ACTIVE) {
            ACTIVE.add(dir.getAbsolutePath());
            Set<String> all = read();
            if (all.add(dir.getAbsolutePath())) write(all);
        }
    }

    /** 解完了、清理完了，或者用户说要留着。 */
    void end(File dir) {
        synchronized (ACTIVE) {
            ACTIVE.remove(dir.getAbsolutePath());
            Set<String> all = read();
            if (all.remove(dir.getAbsolutePath())) write(all);
        }
    }

    /** 上次留下的半截文件夹。已经不在的划掉；空的顺手删掉，不用问。 */
    List<File> leftovers() {
        synchronized (ACTIVE) {
            List<File> out = new ArrayList<>();
            Set<String> all = read();
            boolean changed = false;
            for (String p : new ArrayList<>(all)) {
                if (ACTIVE.contains(p)) continue;
                File f = new File(p);
                String[] kids = f.list();
                boolean empty = kids != null && kids.length == 0 && f.delete();
                if (empty || !f.isDirectory()) changed |= all.remove(p);
                else out.add(f);
            }
            if (changed) write(all);
            return out;
        }
    }

    private Set<String> read() {
        Set<String> s = new LinkedHashSet<>();
        if (!log.isFile()) return s;
        try (DataInputStream in = new DataInputStream(new FileInputStream(log))) {
            for (int n = in.readInt(); n > 0; n--) s.add(in.readUTF());
        } catch (IOException e) {
            s.clear();      // 记录坏了就当没有，宁可不提示也不乱指
        }
        return s;
    }

    /** 记不下来也不影响解压。 */
    private void write(Set<String> all) {
        if (all.isEmpty()) {
            log.delete();
            return;
        }
        File tmp = new File(log.getPath() + ".tmp");
        try {
            try (FileOutputStream f = new FileOutputStream(tmp); DataOutputStream out = new DataOutputStream(f)) {
                out.writeInt(all.size());
                for (String p : all) out.writeUTF(p);
                out.flush();
                f.getFD().sync();      // 马上落盘，突然没电也还在
            }
            if (!tmp.renameTo(log)) {
                log.delete();
                tmp.renameTo(log);
            }
        } catch (IOException e) {
            tmp.delete();
        }
    }
}

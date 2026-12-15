package com.jieyahe.app;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 闪退记录，按「数据最小化」来做：
 * <ul>
 * <li>只存在手机里启封自己的私有文件夹。启封没有联网权限，记录发不出去，只有用户自己复制才会离开手机。</li>
 * <li>只记修 bug 必需的：启封版本、安卓版本、时间（到分钟）、出错的异常类型和代码位置（类名、方法名、行号）。</li>
 * <li>不记异常的说明文字（里面可能带文件名、路径），不记手机型号、文件内容、操作过程。</li>
 * <li>最多留 3 条，超过 30 天自动删除。用户可以随时删除，也可以在设置里关掉。</li>
 * </ul>
 * 不依赖安卓，可以在电脑上测试。
 */
final class CrashLog {

    private CrashLog() {}

    static final int KEEP = 3;
    static final long MAX_AGE = 30L * 24 * 3600 * 1000;
    static final int MAX_FRAMES = 25;
    static final int MAX_CAUSES = 3;
    private static final String PREFIX = "crash-", SUFFIX = ".txt";

    /** 把异常变成一段记录：只有类型和代码位置，没有说明文字。 */
    static String format(Throwable t, String appVersion, int sdk, long time) {
        StringBuilder b = new StringBuilder();
        b.append("Qifeng ").append(appVersion).append(" · Android API ").append(sdk).append('\n');
        b.append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(time))).append('\n');
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable c = t;
        for (int depth = 0; c != null && depth < MAX_CAUSES && seen.add(c); depth++) {
            if (depth > 0) b.append("Caused by: ");
            b.append(c.getClass().getName()).append('\n');
            StackTraceElement[] st = c.getStackTrace();
            int n = Math.min(st.length, MAX_FRAMES);
            for (int i = 0; i < n; i++) b.append("  at ").append(frame(st[i])).append('\n');
            if (st.length > n) b.append("  … ").append(st.length - n).append(" more\n");
            c = c.getCause();
        }
        return b.toString();
    }

    /** 代码位置：类名.方法名(源文件:行号)。 */
    static String frame(StackTraceElement e) {
        String file = e.getFileName();
        int line = e.getLineNumber();
        return e.getClassName() + "." + e.getMethodName() + "("
                + (file == null ? "?" : file) + (line >= 0 ? ":" + line : "") + ")";
    }

    /** 存一条，顺便清掉太旧、太多的。 */
    static void save(File dir, String text, long now) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("mkdirs");
        File f = new File(dir, PREFIX + now + SUFFIX);
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
        prune(dir, now);
    }

    /** 删掉超过 30 天的，只留最新的 3 条。 */
    static void prune(File dir, long now) {
        List<File> all = list(dir);
        for (int i = 0; i < all.size(); i++) {
            File f = all.get(i);
            if (i >= KEEP || now - timeOf(f) > MAX_AGE) f.delete();
        }
    }

    /** 记录文件，最新的在前。 */
    static List<File> list(File dir) {
        List<File> out = new ArrayList<>();
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) if (f.isFile() && timeOf(f) > 0) out.add(f);
        out.sort((a, b) -> Long.compare(timeOf(b), timeOf(a)));
        return out;
    }

    static long newest(File dir) {
        List<File> l = list(dir);
        return l.isEmpty() ? 0 : timeOf(l.get(0));
    }

    static long timeOf(File f) {
        String n = f.getName();
        if (!n.startsWith(PREFIX) || !n.endsWith(SUFFIX)) return 0;
        try {
            return Long.parseLong(n.substring(PREFIX.length(), n.length() - SUFFIX.length()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 全部记录连在一起，用来复制。 */
    static String readAll(File dir) {
        StringBuilder b = new StringBuilder();
        for (File f : list(dir)) {
            try {
                if (b.length() > 0) b.append("\n----\n");
                b.append(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            } catch (IOException ignored) {
            }
        }
        return b.toString();
    }

    static void clear(File dir) {
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }
}

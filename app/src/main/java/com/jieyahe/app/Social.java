package com.jieyahe.app;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 找出微信、QQ 存到手机里的文件，并按类型分好。
 *
 * 安卓 11 起，别的 App 读不了 Android/data 里微信、QQ 自己的文件夹；
 * 这里只扫它们放到公共位置的文件（比如「保存到手机」之后），旧版本和老系统的位置也一起扫。
 */
final class Social {

    private Social() {}

    enum App {
        WECHAT("微信", new String[][]{
                {"Download/WeiXin", "微信下载"},
                {"Pictures/WeiXin", "微信图片"},
                {"DCIM/WeiXin", "微信图片"},
                {"Movies/WeiXin", "微信视频"},
                {"Documents/WeiXin", "微信文档"},
                {"tencent/MicroMsg/Download", "旧版微信下载"},
                {"tencent/MicroMsg/WeiXin", "旧版微信图片"},
                {"Android/data/com.tencent.mm/MicroMsg/Download", "微信内部文件"},
        }),
        QQ("QQ", new String[][]{
                {"Download/QQ", "QQ 下载"},
                {"Pictures/QQ", "QQ 图片"},
                {"DCIM/QQ", "QQ 图片"},
                {"Movies/QQ", "QQ 视频"},
                {"Tencent/QQfile_recv", "旧版 QQ 接收"},
                {"Tencent/QQ_Images", "旧版 QQ 图片"},
                {"Android/data/com.tencent.mobileqq/Tencent/QQfile_recv", "QQ 内部文件"},
        });

        final String label;
        final String[][] roots;

        App(String label, String[][] roots) {
            this.label = label;
            this.roots = roots;
        }
    }

    enum Cat {
        ALL("全部"), DOC("文档"), IMAGE("图片"), VIDEO("视频"), ARCHIVE("压缩包"), APK("安装包"), OTHER("其他");

        final String label;

        Cat(String label) {
            this.label = label;
        }
    }

    static final class Found {
        final File f;
        final String name, ext, source;
        final long size, time;
        final Cat cat;

        Found(File f, long size, long time, String source) {
            this.f = f;
            this.name = f.getName();
            int dot = name.lastIndexOf('.');
            this.ext = dot > 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
            this.size = size;
            this.time = time;
            this.source = source;
            this.cat = catOf(name, ext);
        }
    }

    static final class Result {
        final List<Found> files = new ArrayList<>();
        final List<String> scanned = new ArrayList<>();   // 实际找到并读到的位置
        boolean truncated;                                 // 文件太多，只读了一部分
    }

    static final int MAX_FILES = 20000;
    static final int MAX_DEPTH = 6;

    static Cat catOf(String name, String ext) {
        switch (ext) {
            case "pdf": case "doc": case "docx": case "xls": case "xlsx": case "ppt": case "pptx":
            case "txt": case "md": case "csv": case "rtf": case "wps": case "et": case "dps":
            case "odt": case "ods": case "odp": case "epub": case "pages": case "numbers": case "key":
                return Cat.DOC;
            case "jpg": case "jpeg": case "png": case "webp": case "gif": case "bmp": case "heic": case "heif":
                return Cat.IMAGE;
            case "mp4": case "mov": case "3gp": case "mkv": case "webm": case "avi": case "m4v": case "flv": case "wmv":
                return Cat.VIDEO;
            case "apk": case "apks": case "xapk":
                return Cat.APK;
            default:
                return Archives.isArchiveName(name) ? Cat.ARCHIVE : Cat.OTHER;
        }
    }

    /** 扫描一个 App 的所有已知位置。storage 是手机内部存储根目录。会被 cancelled 打断。 */
    static Result scan(File storage, App app, java.util.function.BooleanSupplier cancelled) {
        Result r = new Result();
        Set<String> seenDirs = new HashSet<>();
        for (String[] root : app.roots) {
            File dir = new File(storage, root[0]);
            String key = canon(dir);
            if (!seenDirs.add(key)) continue;          // 文件系统不分大小写时 tencent / Tencent 是同一个
            if (!dir.isDirectory() || dir.listFiles() == null) continue;
            r.scanned.add(root[1]);
            walk(dir, root[1], 0, r, seenDirs, cancelled);
            if (r.truncated || cancelled.getAsBoolean()) break;
        }
        return r;
    }

    private static void walk(File dir, String source, int depth, Result r, Set<String> seenDirs,
                             java.util.function.BooleanSupplier cancelled) {
        if (depth > MAX_DEPTH || cancelled.getAsBoolean()) return;
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (r.files.size() >= MAX_FILES) {
                r.truncated = true;
                return;
            }
            String n = f.getName();
            if (n.startsWith(".")) continue;            // 缩略图缓存等隐藏文件
            BasicFileAttributes a;
            try {
                a = Files.readAttributes(f.toPath(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            } catch (IOException | RuntimeException e) {
                continue;
            }
            if (a.isSymbolicLink()) continue;           // 不跟快捷方式，免得绕圈或跑出去
            if (a.isDirectory()) {
                if (seenDirs.add(canon(f))) walk(f, source, depth + 1, r, seenDirs, cancelled);
            } else if (a.isRegularFile()) {
                r.files.add(new Found(f, a.size(), a.lastModifiedTime().toMillis(), source));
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

    static int count(List<Found> l, Cat c) {
        if (c == Cat.ALL) return l.size();
        int n = 0;
        for (Found x : l) if (x.cat == c) n++;
        return n;
    }

    static long bytes(List<Found> l) {
        long s = 0;
        for (Found x : l) s += x.size;
        return s;
    }

    /** cat 分类里、早于 before 的文件。 */
    static List<Found> olderThan(List<Found> l, Cat c, long before) {
        List<Found> out = new ArrayList<>();
        for (Found x : l) if ((c == Cat.ALL || x.cat == c) && x.time < before) out.add(x);
        return out;
    }
}

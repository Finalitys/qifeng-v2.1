package com.jieyahe.app;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 找出微信、QQ、Telegram 等聊天 App，以及各家网盘 App 存到手机里的文件，并按类型分好。
 * 启封不联网：网盘里的文件要先在网盘 App 里下载到手机，这里才看得到。
 *
 * 安卓 11 起，别的 App 读不了 Android/data 里微信、QQ 自己的文件夹；
 * 这里只扫它们放到公共位置的文件（比如「保存到手机」之后），旧版本和老系统的位置也一起扫。
 */
final class Social {

    private Social() {}

    /** 聊天 App，还是网盘 App。 */
    enum Group {SOCIAL, CLOUD}

    enum App {
        WECHAT("微信", Group.SOCIAL, null, new String[][]{
                {"Download/WeiXin", "微信下载"},
                {"Pictures/WeiXin", "微信图片"},
                {"DCIM/WeiXin", "微信图片"},
                {"Movies/WeiXin", "微信视频"},
                {"Documents/WeiXin", "微信文档"},
                {"tencent/MicroMsg/Download", "旧版微信下载"},
                {"tencent/MicroMsg/WeiXin", "旧版微信图片"},
                {"Android/data/com.tencent.mm/MicroMsg/Download", "微信内部文件"},
        }),
        QQ("QQ", Group.SOCIAL, null, new String[][]{
                {"Download/QQ", "QQ 下载"},
                {"Pictures/QQ", "QQ 图片"},
                {"DCIM/QQ", "QQ 图片"},
                {"Movies/QQ", "QQ 视频"},
                {"Tencent/QQfile_recv", "旧版 QQ 接收"},
                {"Tencent/QQ_Images", "旧版 QQ 图片"},
                {"Android/data/com.tencent.mobileqq/Tencent/QQfile_recv", "QQ 内部文件"},
        }),
        TELEGRAM("Telegram", Group.SOCIAL, "telegram|telegram x|nekogram|nagram",
                paths("Android/media/org.telegram.messenger/Telegram")),
        X("X", Group.SOCIAL, "twitter|x", paths()),
        WHATSAPP("WhatsApp", Group.SOCIAL, null, paths(
                "Android/media/com.whatsapp/WhatsApp/Media",
                "Android/media/com.whatsapp.w4b/WhatsApp Business/Media",
                "WhatsApp/Media", "Pictures/WhatsApp", "Movies/WhatsApp", "Download/WhatsApp")),
        LINE("LINE", Group.SOCIAL, "line|line_movie", paths()),
        DISCORD("Discord", Group.SOCIAL, "discord", paths()),
        INSTAGRAM("Instagram", Group.SOCIAL, "instagram", paths()),
        MESSENGER("Messenger", Group.SOCIAL, "messenger|facebook", paths()),
        SIGNAL("Signal", Group.SOCIAL, "signal", paths()),
        WEIBO("微博", Group.SOCIAL, "weibo|微博", paths("sina/weibo/save", "sina/weibo/weibo")),
        XHS("小红书", Group.SOCIAL, "xhs|xiaohongshu|小红书|rednote", paths()),
        DINGTALK("钉钉", Group.SOCIAL, "dingtalk|钉钉", paths()),
        WECOM("企业微信", Group.SOCIAL, "wxwork|weixinwork|企业微信", paths("tencent/WeixinWork/filecache")),
        FEISHU("飞书", Group.SOCIAL, "feishu|lark|飞书", paths()),

        BAIDU("百度网盘", Group.CLOUD, "baidunetdisk|baiduyun|百度网盘", paths()),
        ALIYUN("阿里云盘", Group.CLOUD, "adrive|aliyundrive|aliyunpan|阿里云盘", paths()),
        QUARK("夸克", Group.CLOUD, "quark|quarkdownload|夸克|夸克网盘", paths("Quark/Download")),
        P115("115", Group.CLOUD, "115|115yun|115pan|115网盘", paths()),
        P123("123云盘", Group.CLOUD, "123pan|123yunpan|123云盘", paths()),
        TIANYI("天翼云盘", Group.CLOUD, "ecloud|cloud189|tianyiyun|天翼云盘", paths()),
        MCLOUD("移动云盘", Group.CLOUD, "mcloud|caiyun|和彩云|移动云盘", paths()),
        XUNLEI("迅雷", Group.CLOUD, "xunlei|thunder|thunderdownload|迅雷|迅雷下载", paths()),
        PIKPAK("PikPak", Group.CLOUD, "pikpak", paths()),
        NUTSTORE("坚果云", Group.CLOUD, "nutstore|坚果云", paths()),
        ONEDRIVE("OneDrive", Group.CLOUD, "onedrive", paths()),

        // 用户自己添加的文件夹（自动没认出来的 App，可以手动加）
        MINE_SOCIAL("我添加的", Group.SOCIAL, null, paths()),
        MINE_CLOUD("我添加的", Group.CLOUD, null, paths());

        final String label;
        final Group group;
        final java.util.regex.Pattern find;   // 在常见位置找名字对得上的文件夹（不分大小写）
        final String[][] roots;              // 一定要看的位置：{路径, 显示的名字}

        App(String label, Group group, String find, String[][] roots) {
            this.label = label;
            this.group = group;
            this.find = find == null ? null : java.util.regex.Pattern.compile("(?i)(?:" + find + ")");
            this.roots = roots;
        }
    }

    /** 只给路径的位置，显示的名字就用路径。 */
    private static String[][] paths(String... ps) {
        String[][] r = new String[ps.length][];
        for (int i = 0; i < ps.length; i++) r[i] = new String[]{ps[i], ps[i]};
        return r;
    }

    /** 按名字找 App 文件夹时看的位置（手机根目录和几个公共文件夹的第一层）。 */
    static final String[] PARENTS = {"", "Download", "Pictures", "DCIM", "Movies", "Documents", "Music"};

    static Map<String, String[]> listParents(File storage) {
        Map<String, String[]> m = new HashMap<>();
        for (String p : PARENTS) {
            String[] kids = (p.isEmpty() ? storage : new File(storage, p)).list();
            if (kids != null) m.put(p, kids);
        }
        return m;
    }

    /** 用户自己添加的文件夹（相对手机存储根目录的路径），由界面从设置里读出来放进来。 */
    static final Map<Group, List<String>> custom = new java.util.EnumMap<>(Group.class);

    static App mine(Group g) {
        return g == Group.CLOUD ? App.MINE_CLOUD : App.MINE_SOCIAL;
    }

    static boolean isMine(App a) {
        return a == App.MINE_SOCIAL || a == App.MINE_CLOUD;
    }

    /** 把手机里的一个文件夹变成相对路径；不在手机存储里、或者就是 Android/data 这类读不了的返回 null。 */
    static String relative(File storage, File dir) {
        try {
            String root = storage.getCanonicalPath(), d = dir.getCanonicalPath();
            if (d.equals(root)) return "";
            if (!d.startsWith(root + File.separator)) return null;
            return d.substring(root.length() + 1).replace(File.separatorChar, '/');
        } catch (IOException e) {
            return null;
        }
    }

    /** 这个 App 在这台手机上可能的位置：固定的 + 按名字找到的。 */
    static List<String[]> rootsOn(File storage, App app, Map<String, String[]> kids) {
        if (isMine(app)) {
            List<String[]> out = new ArrayList<>();
            List<String> c = custom.get(app.group);
            if (c != null) for (String rel : c) {
                String name = rel.isEmpty() ? "/" : rel.substring(rel.lastIndexOf('/') + 1);
                out.add(new String[]{rel, name});
            }
            return out;
        }
        List<String[]> out = new ArrayList<>(java.util.Arrays.asList(app.roots));
        if (app.find == null) return out;
        for (String p : PARENTS) {
            String[] ks = kids.get(p);
            if (ks == null) continue;
            for (String k : ks) {
                if (k.startsWith(".") || !app.find.matcher(k).matches()) continue;
                File d = new File(p.isEmpty() ? storage : new File(storage, p), k);
                if (!d.isDirectory()) continue;
                String rel = p.isEmpty() ? k : p + "/" + k;
                out.add(new String[]{rel, rel});
            }
        }
        return out;
    }

    /** 这一类里，手机上真的有文件夹的 App。 */
    static List<App> present(File storage, Group g) {
        Map<String, String[]> kids = listParents(storage);
        List<App> out = new ArrayList<>();
        for (App a : App.values()) {
            if (a.group != g) continue;
            for (String[] r : rootsOn(storage, a, kids)) {
                File d = new File(storage, r[0]);
                if (d.isDirectory() && d.canRead() && d.list() != null) {
                    out.add(a);
                    break;
                }
            }
        }
        return out;
    }

    static List<String> names(Group g) {
        List<String> out = new ArrayList<>();
        for (App a : App.values()) if (a.group == g && !isMine(a)) out.add(a.label);
        return out;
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
        for (String[] root : rootsOn(storage, app, listParents(storage))) {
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

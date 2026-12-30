package com.jieyahe.app;

import net.lingala.zip4j.io.outputstream.ZipOutputStream;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.tukaani.xz.LZMA2Options;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 文件管理用到的操作：复制、移动、算大小、压缩成 zip / 7z。不依赖安卓，可以在电脑上测试。 */
final class FileOps {

    private FileOps() {}

    private static boolean isLink(File f) {
        try {
            return Files.isSymbolicLink(f.toPath());
        } catch (Exception e) {
            return false;
        }
    }

    /** {总字节数, 文件数, 文件夹数}；不跟随快捷方式（链接），防止死循环。 */
    static long[] measure(File f) {
        long[] r = new long[3];
        measure(f, r, 0);
        return r;
    }

    private static void measure(File f, long[] r, int depth) {
        if (depth > 64 || isLink(f)) return;
        if (f.isDirectory()) {
            if (depth > 0) r[2]++;
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) measure(k, r, depth + 1);
        } else {
            r[0] += f.length();
            r[1]++;
        }
    }

    /**
     * 别的 App 送来的文件，系统告诉我们的真实位置（link）换成手机存储里的相对路径。
     * user 是手机用户编号（一般是 0）。不在公共存储里、或在别人的私有文件夹（Android/data）里，返回 null。
     */
    static String storagePath(String link, String user) {
        if (link == null || !user.matches("\\d+")) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(?:/storage/emulated|/data/media|/mnt/[a-z_]+/\\d+/emulated)/" + user + "/(.+)$").matcher(link);
        if (!m.matches()) return null;
        String rel = m.group(1), low = rel.toLowerCase(java.util.Locale.ROOT);
        if (low.startsWith("android/data/") || low.startsWith("android/obb/")) return null;
        for (String part : rel.split("/")) if (part.equals("..")) return null;
        return rel;
    }

    /** 文件夹里重名时自动改成「名字 (2).后缀」。 */
    static File unique(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = name, ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }
        for (int i = 2; ; i++) {
            f = new File(dir, base + " (" + i + ")" + ext);
            if (!f.exists()) return f;
        }
    }

    /** child 是否就是 parent 或在它里面（防止把文件夹粘贴进自己里面）。 */
    static boolean isInside(File child, File parent) {
        try {
            String c = child.getCanonicalPath(), p = parent.getCanonicalPath();
            return c.equals(p) || c.startsWith(p + File.separator);
        } catch (IOException e) {
            return true;
        }
    }

    /** 从 base 到 dir 一层一层的文件夹，两头都算；dir 不在 base 里面就只有 dir 自己。 */
    static List<File> crumbs(File dir, File base) {
        List<File> out = new ArrayList<>();
        for (File d = dir; d != null; d = d.getParentFile()) {
            out.add(0, d);
            if (d.equals(base)) return out;
        }
        return Collections.singletonList(dir);
    }

    /** 把 src 复制到 dstDir 里，返回新文件。 */
    static File copy(File src, File dstDir, Archives.Progress p) throws IOException {
        if (isInside(dstDir, src)) throw new IOException(L.t("不能复制到自己里面"));
        File dst = unique(dstDir, src.getName());
        copyWhole(src, dst, p);
        return dst;
    }

    /** dst 是刚取的新名字：复制到一半取消或出错，就把它清掉，不留看着完整、其实不全的文件。 */
    private static void copyWhole(File src, File dst, Archives.Progress p) throws IOException {
        boolean ok = false;
        try {
            copyInto(src, dst, p, 0);
            ok = true;
        } finally {
            if (!ok) deleteRecursive(dst);
        }
    }

    private static void copyInto(File src, File dst, Archives.Progress p, int depth) throws IOException {
        if (p.cancelled()) throw new Archives.CancelledException();
        if (isLink(src)) return;
        if (depth > 64) throw new IOException(L.t("文件夹套得太深了，没法复制"));
        if (src.isDirectory()) {
            if (!dst.mkdirs() && !dst.isDirectory()) throw new IOException(L.t("无法创建文件夹：") + dst.getName());
            File[] kids = src.listFiles();
            if (kids != null) for (File k : kids) copyInto(k, new File(dst, k.getName()), p, depth + 1);
        } else {
            p.onFile(src.getName());
            try (InputStream in = new FileInputStream(src)) {
                Archives.writeTo(in, dst, p);
            }
            dst.setLastModified(src.lastModified());
        }
    }

    /** 移动：同一个存储里直接改路径，瞬间完成；不行再复制后删除。 */
    static File move(File src, File dstDir, Archives.Progress p) throws IOException {
        if (isInside(dstDir, src)) throw new IOException(L.t("不能移动到自己里面"));
        File dst = unique(dstDir, src.getName());
        if (src.renameTo(dst)) return dst;
        copyWhole(src, dst, p);      // 没复制全会报错，走不到下面的删除
        deleteRecursive(src);
        return dst;
    }

    static void deleteRecursive(File f) {
        if (f == null) return;
        if (!isLink(f)) {
            File[] kids = f.isDirectory() ? f.listFiles() : null;
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }

    /**
     * 压缩成 zip（文件名用 UTF-8，电脑上也不会乱码）。
     * password 不为空时用 AES-256 加密，和 WinRAR / 7-Zip / Bandizip 都兼容。
     */
    static void zip(List<File> sources, File out, char[] password, Archives.Progress p) throws IOException {
        boolean ok = false;
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out), 64 * 1024),
                password != null && password.length > 0 ? password : null)) {
            for (File s : sources) add(zos, s, s.getName(), password, p, 0);
            ok = true;
        } finally {
            if (!ok) out.delete();
        }
    }

    private static void add(ZipOutputStream zos, File f, String name, char[] pw, Archives.Progress p, int depth) throws IOException {
        if (p.cancelled()) throw new Archives.CancelledException();
        if (isLink(f)) return;
        if (depth > 64) throw new IOException(L.t("文件夹套得太深了，没法压缩"));      // 漏了不说，用户会以为都压进去了
        ZipParameters zp = new ZipParameters();
        zp.setCompressionMethod(CompressionMethod.DEFLATE);
        zp.setCompressionLevel(CompressionLevel.NORMAL);
        zp.setLastModifiedFileTime(f.lastModified());
        if (f.isDirectory()) {
            zp.setFileNameInZip(name + "/");
            zos.putNextEntry(zp);
            zos.closeEntry();
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) add(zos, k, name + "/" + k.getName(), pw, p, depth + 1);
            return;
        }
        if (pw != null && pw.length > 0) {
            zp.setEncryptFiles(true);
            zp.setEncryptionMethod(EncryptionMethod.AES);
            zp.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
        }
        zp.setFileNameInZip(name);
        p.onFile(name);
        zos.putNextEntry(zp);
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = new FileInputStream(f)) {
            int r;
            while ((r = in.read(buf)) != -1) {
                if (p.cancelled()) throw new Archives.CancelledException();
                zos.write(buf, 0, r);
                p.onBytes(r);
            }
        }
        zos.closeEntry();
    }

    /**
     * 压缩成 7z（LZMA2）。字典 4 MB：压得比 zip 小，内存只用几十 MB，低端手机也稳。
     * 这里用的库不能写加密的 7z，要密码请用 zip。
     */
    static void sevenZ(List<File> sources, File out, Archives.Progress p) throws IOException {
        boolean ok = false;
        try (SevenZOutputFile o = new SevenZOutputFile(out)) {
            o.setContentMethods(Collections.singletonList(
                    new SevenZMethodConfiguration(SevenZMethod.LZMA2, new LZMA2Options(4))));
            for (File s : sources) add7(o, s, s.getName(), p, 0);
            o.finish();
            ok = true;
        } finally {
            if (!ok) out.delete();
        }
    }

    private static void add7(SevenZOutputFile o, File f, String name, Archives.Progress p, int depth) throws IOException {
        if (p.cancelled()) throw new Archives.CancelledException();
        if (isLink(f)) return;
        if (depth > 64) throw new IOException(L.t("文件夹套得太深了，没法压缩"));
        SevenZArchiveEntry e = o.createArchiveEntry(f, name);
        if (f.isDirectory()) {
            o.putArchiveEntry(e);
            o.closeArchiveEntry();
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) add7(o, k, name + "/" + k.getName(), p, depth + 1);
            return;
        }
        p.onFile(name);
        o.putArchiveEntry(e);
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = new FileInputStream(f)) {
            int r;
            while ((r = in.read(buf)) != -1) {
                if (p.cancelled()) throw new Archives.CancelledException();
                o.write(buf, 0, r);
                p.onBytes(r);
            }
        }
        o.closeArchiveEntry();
    }
}

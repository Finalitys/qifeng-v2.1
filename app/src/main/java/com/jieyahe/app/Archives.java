package com.jieyahe.app;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;

import org.apache.commons.compress.PasswordRequiredException;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 各种压缩格式的读取和解压。 */
final class Archives {

    private Archives() {}

    // ---------- 公共类型 ----------

    static final class Item {
        final String path;
        final long size;      // -1 表示未知
        final boolean dir;
        final boolean encrypted;

        Item(String path, long size, boolean dir, boolean encrypted) {
            this.path = path;
            this.size = size;
            this.dir = dir;
            this.encrypted = encrypted;
        }
    }

    /** 需要密码，或密码不对。 */
    static final class NeedPasswordException extends Exception {
        final boolean wrong;

        NeedPasswordException(boolean wrong) {
            super(wrong ? L.t("密码不对") : L.t("需要密码"));
            this.wrong = wrong;
        }
    }

    /** 可以直接展示给用户的错误。 */
    static final class FriendlyException extends Exception {
        FriendlyException(String msg) {
            super(msg);
        }
    }

    static final class CancelledException extends RuntimeException {
    }

    interface Progress {
        boolean cancelled();

        void onFile(String name);

        void onBytes(long n);
    }

    abstract static class Engine implements Closeable {
        /** 只解压这些（路径和 list() 给的一样）；null 表示全部。 */
        java.util.function.Predicate<String> only;

        /** 这一项要不要跳过（只解压选中的时候）。文件夹由里面的文件自动建出来。 */
        boolean skip(String name, boolean dir) {
            return only != null && (dir || !only.test(name));
        }

        abstract List<Item> list() throws Exception;

        abstract void extract(File out, Progress p) throws Exception;

        @Override
        public void close() throws IOException {
        }
    }

    enum Kind {ZIP, SEVEN_Z, RAR, TAR, GZ, BZ2, XZ, UNKNOWN}

    static String label(Kind k) {
        switch (k) {
            case ZIP: return "ZIP";
            case SEVEN_Z: return "7Z";
            case RAR: return "RAR";
            case TAR: return "TAR";
            case GZ: return "GZ";
            case BZ2: return "BZ2";
            case XZ: return "XZ";
            default: return "";
        }
    }

    // ---------- 识别格式 ----------

    static Kind detect(File f, String name) throws IOException {
        byte[] h = new byte[512];
        int n;
        try (InputStream in = openParts(f)) {
            n = readFully(in, h);
        }
        if (n >= 4 && h[0] == 0x50 && h[1] == 0x4B && (h[2] == 3 || h[2] == 5 || h[2] == 7)) return Kind.ZIP;
        if (sig(h, n, 0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C)) return Kind.SEVEN_Z;
        if (sig(h, n, 0x52, 0x61, 0x72, 0x21, 0x1A, 0x07)) return Kind.RAR;
        if (sig(h, n, 0x1F, 0x8B)) return Kind.GZ;
        if (sig(h, n, 0x42, 0x5A, 0x68)) return Kind.BZ2;
        if (sig(h, n, 0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00)) return Kind.XZ;
        if (isUstar(h, n)) return Kind.TAR;
        String l = name == null ? "" : name.toLowerCase(Locale.ROOT);
        Matcher nm = NUMBERED.matcher(l);
        if (nm.matches()) l = nm.group(1);
        l = ZIP_OLD.matcher(l).replaceAll("$1.zip");
        if (l.endsWith(".zip")) return Kind.ZIP;
        if (l.endsWith(".tar")) return Kind.TAR;
        return Kind.UNKNOWN;
    }

    static boolean isArchiveName(String name) {
        String l = name.toLowerCase(Locale.ROOT);
        String[] exts = {".zip", ".7z", ".rar", ".tar", ".gz", ".tgz", ".bz2", ".tbz2", ".xz", ".txz"};
        for (String e : exts) if (l.endsWith(e)) return true;
        return isSplitName(name);
    }

    // ---------- 分卷 ----------

    private static final Pattern RAR_PART = Pattern.compile("(?i)^(.*)\\.part(\\d+)\\.rar$");
    private static final Pattern RAR_OLD = Pattern.compile("(?i)^(.*)\\.r(\\d\\d)$");
    private static final Pattern ZIP_OLD = Pattern.compile("(?i)^(.*)\\.z(\\d\\d)$");
    private static final Pattern NUMBERED = Pattern.compile("(?i)^(.*)\\.(\\d{3})$");

    /** 名字看起来是分卷的一部分：xxx.part2.rar、xxx.r00、xxx.z01、xxx.7z.001 …… */
    static boolean isSplitName(String name) {
        if (name == null) return false;
        Matcher m = RAR_PART.matcher(name);
        return m.matches() || RAR_OLD.matcher(name).matches() || ZIP_OLD.matcher(name).matches()
                || NUMBERED.matcher(name).matches();
    }

    /** 点的是中间某一卷时，换成第一卷（同一个文件夹里找）。找不到就原样返回。 */
    static File firstVolume(File f) {
        File dir = f.getParentFile();
        if (dir == null) return f;
        String n = f.getName();
        Matcher m = RAR_PART.matcher(n);
        if (m.matches()) {
            String digits = m.group(2);
            StringBuilder one = new StringBuilder();
            for (int i = 1; i < digits.length(); i++) one.append('0');
            one.append('1');
            File c = new File(dir, m.group(1) + n.substring(m.end(1), m.start(2)) + one + n.substring(m.end(2)));
            return c.isFile() ? c : f;
        }
        m = RAR_OLD.matcher(n);
        if (m.matches()) {
            File c = findIgnoreCase(dir, m.group(1) + ".rar");
            return c != null ? c : f;
        }
        m = ZIP_OLD.matcher(n);
        if (m.matches()) {   // WinZip 式分卷：目录在最后的 .zip 里，从它打开
            File c = findIgnoreCase(dir, m.group(1) + ".zip");
            return c != null ? c : f;
        }
        m = NUMBERED.matcher(n);
        if (m.matches()) {
            File c = new File(dir, m.group(1) + "." + "001");
            return c.isFile() ? c : f;
        }
        return f;
    }

    private static File findIgnoreCase(File dir, String name) {
        File c = new File(dir, name);
        if (c.isFile()) return c;
        String[] all = dir.list();
        if (all != null) for (String s : all) if (s.equalsIgnoreCase(name)) return new File(dir, s);
        return null;
    }

    /** xxx.7z.001 这类按编号切开的分卷：按顺序列出 001、002……（遇到缺号就停）。不是这种就返回只含自己的列表。 */
    static List<File> numberedParts(File first) {
        List<File> out = new ArrayList<>();
        Matcher m = NUMBERED.matcher(first.getName());
        if (!m.matches() || first.getParentFile() == null) {
            out.add(first);
            return out;
        }
        for (int i = 1; i < 1000; i++) {
            File c = new File(first.getParentFile(), m.group(1) + String.format(Locale.ROOT, ".%03d", i));
            if (!c.isFile()) break;
            out.add(c);
        }
        if (out.isEmpty()) out.add(first);
        return out;
    }

    /** 把编号分卷按顺序接成一个流来读。 */
    static InputStream openParts(File first) throws IOException {
        List<File> parts = numberedParts(first);
        if (parts.size() == 1) return new FileInputStream(parts.get(0));
        java.util.Vector<InputStream> v = new java.util.Vector<>();
        try {
            for (File p : parts) v.add(new FileInputStream(p));
        } catch (IOException e) {
            for (InputStream in : v) in.close();
            throw e;
        }
        return new java.io.SequenceInputStream(v.elements());
    }

    /** 去掉压缩包扩展名，作为解压文件夹的名字。 */
    static String baseName(String name) {
        if (name == null) name = "";
        Matcher sm = NUMBERED.matcher(name);
        if (sm.matches()) name = sm.group(1);                    // xxx.7z.001 → xxx.7z
        sm = RAR_PART.matcher(name);
        if (sm.matches()) name = sm.group(1) + ".rar";           // xxx.part1.rar → xxx.rar
        sm = RAR_OLD.matcher(name);
        if (sm.matches()) name = sm.group(1) + ".rar";
        sm = ZIP_OLD.matcher(name);
        if (sm.matches()) name = sm.group(1) + ".zip";
        String l = name.toLowerCase(Locale.ROOT);
        String[] exts = {".tar.gz", ".tar.bz2", ".tar.xz", ".tgz", ".tbz2", ".txz", ".zip", ".7z", ".rar", ".tar", ".gz", ".bz2", ".xz"};
        String b = name;
        for (String e : exts) {
            if (l.endsWith(e)) {
                b = name.substring(0, name.length() - e.length());
                break;
            }
        }
        b = cleanName(b.trim());
        return b.isEmpty() ? L.t("解压文件") : b;
    }

    static Engine open(File f, String display, Kind k, char[] pw) throws Exception {
        switch (k) {
            case ZIP: return new ZipEngine(f, pw);
            case SEVEN_Z: return new SevenZEngine(f, display, pw);
            case RAR: return new RarEngine(f, pw);
            default: return new TarEngine(f, display, k);
        }
    }

    // ---------- ZIP ----------

    static final class ZipEngine extends Engine {
        private ZipFile zf;
        private final char[] pw;

        ZipEngine(File f, char[] pw) throws IOException {
            this.pw = pw;
            // 先按 UTF-8 读文件名；出现乱码就换成 GBK（Windows 中文系统压的包）
            zf = openWith(f, StandardCharsets.UTF_8);
            boolean bad = false;
            for (net.lingala.zip4j.model.FileHeader fh : zf.getFileHeaders()) {
                if (fh.getFileName() != null && fh.getFileName().indexOf('�') >= 0) {
                    bad = true;
                    break;
                }
            }
            if (bad) {
                zf.close();
                zf = openWith(f, Charset.forName("GBK"));
            }
            if (pw != null) zf.setPassword(pw);
        }

        private static ZipFile openWith(File f, Charset cs) {
            ZipFile z = new ZipFile(f);
            z.setCharset(cs);
            return z;
        }

        @Override
        List<Item> list() throws Exception {
            List<Item> out = new ArrayList<>();
            for (net.lingala.zip4j.model.FileHeader fh : zf.getFileHeaders()) {
                out.add(new Item(fh.getFileName(), fh.getUncompressedSize(), fh.isDirectory(), fh.isEncrypted()));
            }
            return out;
        }

        @Override
        void extract(File out, Progress p) throws Exception {
            Names names = new Names(out);
            for (net.lingala.zip4j.model.FileHeader fh : zf.getFileHeaders()) {
                if (p.cancelled()) throw new CancelledException();
                if (skip(fh.getFileName(), fh.isDirectory())) continue;
                File dst = names.place(fh.getFileName(), fh.isDirectory());
                if (dst == null) continue;
                if (fh.isDirectory()) {
                    dst.mkdirs();
                    continue;
                }
                if (fh.isEncrypted() && pw == null) throw new NeedPasswordException(false);
                p.onFile(fh.getFileName());
                try (InputStream in = zf.getInputStream(fh)) {
                    writeTo(in, dst, p);
                } catch (ZipException e) {
                    if (e.getType() == ZipException.Type.WRONG_PASSWORD
                            || (fh.isEncrypted() && e.getType() == ZipException.Type.CHECKSUM_MISMATCH)) {
                        throw new NeedPasswordException(true);
                    }
                    throw e;
                } catch (IOException e) {
                    if (fh.isEncrypted() && !(e instanceof java.io.FileNotFoundException)
                            && findCancel(e) == null && !isNoSpace(e)) {
                        throw new NeedPasswordException(true);
                    }
                    throw e;
                }
                if (fh.getLastModifiedTime() != 0) keepTime(dst, fh.getLastModifiedTimeEpoch());
            }
        }

        @Override
        public void close() throws IOException {
            zf.close();
        }
    }

    // ---------- 7Z ----------

    static final class SevenZEngine extends Engine {
        private final SevenZFile sz;
        private final String defaultName;
        private final char[] pw;

        SevenZEngine(File f, String display, char[] pw) throws Exception {
            this.pw = pw;
            this.defaultName = baseName(display);
            // 限制解压所需内存，避免超大字典直接把 App 撑爆
            long limitKb = Runtime.getRuntime().maxMemory() / 1024 * 7 / 10;
            List<File> parts = numberedParts(f);
            SevenZFile.Builder b = SevenZFile.builder()
                    .setMaxMemoryLimitKiB((int) Math.min(Integer.MAX_VALUE, limitKb));
            if (parts.size() > 1) {
                b.setSeekableByteChannel(org.apache.commons.compress.utils.MultiReadOnlySeekableByteChannel
                        .forFiles(parts.toArray(new File[0])));
            } else {
                b.setFile(f);
            }
            if (pw != null) b.setPassword(pw);
            try {
                sz = b.get();
            } catch (PasswordRequiredException e) {
                throw new NeedPasswordException(pw != null);
            } catch (IOException e) {
                if (pw != null && !isMemoryLimit(e)) throw new NeedPasswordException(true);
                throw e;
            }
        }

        private String nameOf(SevenZArchiveEntry e) {
            String n = e.getName();
            return (n == null || n.isEmpty()) ? defaultName : n;
        }

        @Override
        List<Item> list() {
            List<Item> out = new ArrayList<>();
            for (SevenZArchiveEntry e : sz.getEntries()) {
                if (e.isAntiItem()) continue;
                out.add(new Item(nameOf(e), e.isDirectory() ? 0 : e.getSize(), e.isDirectory(), false));
            }
            return out;
        }

        @Override
        void extract(File out, Progress p) throws Exception {
            byte[] buf = new byte[64 * 1024];
            Names names = new Names(out);
            try {
                SevenZArchiveEntry e;
                while ((e = sz.getNextEntry()) != null) {
                    if (p.cancelled()) throw new CancelledException();
                    if (e.isAntiItem() || skip(nameOf(e), e.isDirectory())) continue;
                    File dst = names.place(nameOf(e), e.isDirectory());
                    if (dst == null) continue;
                    if (e.isDirectory()) {
                        dst.mkdirs();
                        continue;
                    }
                    p.onFile(nameOf(e));
                    ensureParent(dst);
                    boolean ok = false;
                    try (OutputStream o = new FileOutputStream(dst)) {
                        if (e.hasStream()) {
                            int r;
                            while ((r = sz.read(buf)) != -1) {
                                if (p.cancelled()) throw new CancelledException();
                                o.write(buf, 0, r);
                                p.onBytes(r);
                            }
                        }
                        ok = true;
                    } finally {
                        if (!ok) dst.delete();
                    }
                    if (e.getHasLastModifiedDate()) keepTime(dst, e.getLastModifiedDate().getTime());
                }
            } catch (PasswordRequiredException e) {
                throw new NeedPasswordException(pw != null);
            } catch (IOException e) {
                if (pw != null && !isNoSpace(e) && !isMemoryLimit(e)) throw new NeedPasswordException(true);
                throw e;
            }
        }

        @Override
        public void close() throws IOException {
            sz.close();
        }
    }

    static final String MISSING_PARTS = "分卷不全，缺少后面的分卷。\n请把所有分卷（比如 part1、part2……）下载完整、放在同一个文件夹，再在启封的「文件管理」里点第一卷。";

    // ---------- RAR（RAR4 + RAR5，RarLab 官方 unrar） ----------

    static final class RarEngine extends Engine {
        private final File f;
        private final String pw;
        private boolean encHeaders;
        private boolean volume;

        RarEngine(File f, char[] pw) throws Exception {
            this.f = f;
            this.pw = pw == null ? null : new String(pw);
            Unrar.close(openOrThrow(false)); // 先试着打开，尽早发现需要密码
        }

        private long openOrThrow(boolean extract) throws Exception {
            int[] r = new int[2];
            long h = Unrar.open(f.getAbsolutePath(), pw, extract, r);
            encHeaders = (r[1] & Unrar.ARC_ENC_HEADERS) != 0;
            volume = (r[1] & Unrar.ARC_VOLUME) != 0;
            if (h == 0) throw error(r[0], encHeaders);
            return h;
        }

        private Exception error(int code, boolean encrypted) {
            switch (code) {
                case Unrar.CANCELLED:
                    return new CancelledException();
                case Unrar.MISSING_VOLUME:
                    return new FriendlyException(L.t(MISSING_PARTS));
                case Unrar.MISSING_PASSWORD:
                    return new NeedPasswordException(false);
                case Unrar.BAD_PASSWORD:
                    return new NeedPasswordException(true);
                case Unrar.BAD_DATA:
                case Unrar.BAD_ARCHIVE:
                    if (encrypted || encHeaders) return new NeedPasswordException(pw != null);
                    return new FriendlyException(L.t("压缩包没下载完或者已经损坏，解不开。请重新下载再试。"));
                case Unrar.UNKNOWN:
                case Unrar.EREAD:
                    if (encrypted || encHeaders) return new NeedPasswordException(pw != null);
                    return new FriendlyException(L.t("压缩包没下载完或者已经损坏，解不开。请重新下载再试。"));
                case Unrar.UNKNOWN_FORMAT:
                    return new FriendlyException(L.t("这不是能识别的 RAR 压缩包，可能已经损坏。"));
                case Unrar.EOPEN:
                    if (volume) return new FriendlyException(L.t(MISSING_PARTS));
                    return new FriendlyException(L.t("打不开这个文件。"));
                case Unrar.NO_MEMORY:
                case Unrar.LARGE_DICT:
                    return new FriendlyException(L.t("手机内存不够，解不开这个压缩包（它用了特别大的压缩字典）。"));
                case Unrar.ECREATE:
                case Unrar.EWRITE:
                    return new FriendlyException(L.t("写不进文件，可能是手机存储空间不够了。"));
                default:
                    return new FriendlyException(L.t("解压 RAR 时出错（错误码 ") + code + L.t("）。"));
            }
        }

        @Override
        List<Item> list() throws Exception {
            List<Item> out = new ArrayList<>();
            long h = openOrThrow(false);
            try {
                String[] n = new String[1];
                long[] info = new long[3];
                while (true) {
                    int rc = Unrar.readHeader(h, n, info);
                    if (rc == Unrar.END_ARCHIVE) break;
                    if (rc != 0) throw error(rc, encHeaders);
                    boolean dir = (info[1] & Unrar.FILE_DIRECTORY) != 0;
                    boolean enc = (info[1] & Unrar.FILE_ENCRYPTED) != 0;
                    boolean link = info[2] != 0;
                    if ((info[1] & Unrar.FILE_SPLIT_BEFORE) == 0 && !link) {
                        out.add(new Item(n[0].replace('\\', '/'), dir ? 0 : info[0], dir, enc));
                    }
                    rc = Unrar.process(h, null, null);
                    if (rc != 0) throw error(rc, enc);
                }
            } finally {
                Unrar.close(h);
            }
            return out;
        }

        @Override
        void extract(File out, Progress p) throws Exception {
            long h = openOrThrow(true);
            Names names = new Names(out);
            try {
                String[] n = new String[1];
                long[] info = new long[3];
                while (true) {
                    if (p.cancelled()) throw new CancelledException();
                    int rc = Unrar.readHeader(h, n, info);
                    if (rc == Unrar.END_ARCHIVE) break;
                    if (rc != 0) throw error(rc, encHeaders);
                    String name = n[0].replace('\\', '/');
                    boolean dir = (info[1] & Unrar.FILE_DIRECTORY) != 0;
                    boolean enc = (info[1] & Unrar.FILE_ENCRYPTED) != 0;
                    // 符号链接 / 硬链接一律不创建，防止指向压缩包外面的文件
                    File dst = info[2] != 0 || skip(name, dir) ? null : names.place(name, dir);
                    if (dst == null || dir) {
                        if (dst != null) dst.mkdirs();
                        rc = Unrar.process(h, null, null);
                        if (rc != 0) throw error(rc, enc);
                        continue;
                    }
                    if (enc && pw == null) throw new NeedPasswordException(false);
                    p.onFile(name);
                    ensureParent(dst);
                    rc = Unrar.process(h, dst.getAbsolutePath(), bytes -> {
                        if (p.cancelled()) return false;
                        p.onBytes(bytes);
                        return true;
                    });
                    if (rc != 0) {
                        dst.delete();
                        throw error(rc, enc);
                    }      // 日期由 unrar 自己写好
                }
            } finally {
                Unrar.close(h);
            }
        }
    }

    // ---------- TAR / GZ / BZ2 / XZ ----------

    static final class TarEngine extends Engine {
        private final File f;
        private final Kind k;
        private final boolean isTar;
        private final String singleName;

        TarEngine(File f, String display, Kind k) throws IOException {
            this.f = f;
            this.k = k;
            String l = display == null ? "" : display.toLowerCase(Locale.ROOT);
            if (k == Kind.TAR) {
                isTar = true;
            } else {
                byte[] h = new byte[512];
                int n;
                try (InputStream in = openDecompressed()) {
                    n = readFully(in, h);
                }
                isTar = isUstar(h, n) || l.contains(".tar.") || l.endsWith(".tgz") || l.endsWith(".tbz2") || l.endsWith(".txz");
            }
            // 单文件压缩：xxx.txt.gz → xxx.txt
            String s = display == null ? "" : display;
            int dot = s.lastIndexOf('.');
            if (dot > 0) s = s.substring(0, dot);
            s = cleanName(s.trim());
            singleName = s.isEmpty() ? L.t("解压文件") : s;
        }

        private InputStream openDecompressed() throws IOException {
            InputStream raw = new BufferedInputStream(openParts(f), 64 * 1024);
            try {
                switch (k) {
                    case GZ: return new BufferedInputStream(new GzipCompressorInputStream(raw, true), 64 * 1024);
                    case BZ2: return new BufferedInputStream(new BZip2CompressorInputStream(raw, true), 64 * 1024);
                    case XZ: return new BufferedInputStream(new XZCompressorInputStream(raw, true), 64 * 1024);
                    default: return raw;
                }
            } catch (IOException e) {
                raw.close();
                throw e;
            }
        }

        /** tar 文件名按字节读出，是合法 UTF-8 就用 UTF-8，否则当 GBK（Windows 打的包）。 */
        private static String tarName(TarArchiveEntry e) {
            String s = e.getName();
            for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 0xFF) return s; // PAX 头里已解码好的名字
            byte[] b = s.getBytes(StandardCharsets.ISO_8859_1);
            try {
                return StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(b)).toString();
            } catch (CharacterCodingException ex) {
                return new String(b, Charset.forName("GBK"));
            }
        }

        /**
         * tar 正常结束时有一段全是 0 的结束标记。没下载完的 tar 如果刚好断在两个文件之间，
         * 读起来也像「读完了」，其实后面的文件没了：靠有没有见到结束标记来分辨。
         */
        private static final class TarIn extends TarArchiveInputStream {
            private boolean sawEnd;

            TarIn(InputStream in) {
                super(in, "ISO-8859-1");
            }

            @Override
            protected boolean isEOFRecord(byte[] record) {
                boolean end = super.isEOFRecord(record);
                if (end && record != null) sawEnd = true;
                return end;
            }
        }

        /** 压缩过的（tar.gz 等）断了，解压时自己会报错，不用查。 */
        private void checkEnd(TarIn tin) throws IOException {
            if (k == Kind.TAR && !tin.sawEnd) throw new EOFException("tar end marker missing");
        }

        /**
         * 压缩过的（tar.bz2 等）要读到底，解压库才会核对校验码。数据坏了可能正好变成一段 0，
         * 看着像结束标记：不读完就会少了文件还说成功。
         */
        private void readToEnd(InputStream in, Progress p) throws IOException {
            if (k == Kind.TAR) return;
            byte[] buf = new byte[64 * 1024];
            while (in.read(buf) != -1) if (p.cancelled()) throw new CancelledException();
        }

        /** 单文件压缩的日期：只有 gz 会记，没记是 0。 */
        private long singleTime() {
            if (k == Kind.GZ) {
                try (GzipCompressorInputStream in = new GzipCompressorInputStream(openParts(f))) {
                    return in.getMetaData().getModificationTime() * 1000;
                } catch (IOException ignored) {
                }
            }
            return 0;
        }

        private static boolean skip(TarArchiveEntry e) {
            return e.isSymbolicLink() || e.isLink() || e.isCharacterDevice() || e.isBlockDevice() || e.isFIFO();
        }

        @Override
        List<Item> list() throws Exception {
            List<Item> out = new ArrayList<>();
            if (!isTar) {
                out.add(new Item(singleName, -1, false, false));
                return out;
            }
            try (TarIn tin = new TarIn(openDecompressed())) {
                TarArchiveEntry e;
                while ((e = tin.getNextEntry()) != null) {
                    if (skip(e)) continue;
                    out.add(new Item(tarName(e), e.isDirectory() ? 0 : e.getSize(), e.isDirectory(), false));
                }
                checkEnd(tin);
            }
            return out;
        }

        @Override
        void extract(File out, Progress p) throws Exception {
            if (!isTar) {
                try (InputStream in = openDecompressed()) {
                    File dst = resolve(out, singleName);
                    p.onFile(singleName);
                    writeTo(in, dst, p);
                    keepTime(dst, singleTime());
                }
                return;
            }
            Names names = new Names(out);
            try (InputStream in = openDecompressed(); TarIn tin = new TarIn(in)) {
                TarArchiveEntry e;
                while ((e = tin.getNextEntry()) != null) {
                    if (p.cancelled()) throw new CancelledException();
                    if (skip(e) || !tin.canReadEntryData(e)) continue;
                    String name = tarName(e);
                    if (skip(name, e.isDirectory())) continue;
                    File dst = names.place(name, e.isDirectory());
                    if (dst == null) continue;
                    if (e.isDirectory()) {
                        dst.mkdirs();
                        continue;
                    }
                    p.onFile(name);
                    writeTo(tin, dst, p);
                    keepTime(dst, e.getModTime().getTime());
                }
                checkEnd(tin);
                readToEnd(in, p);
            }
        }
    }

    // ---------- 工具 ----------

    /** 把压缩包里的路径安全地映射到输出目录下（防止 ../ 跳出目录）。 */
    static File resolve(File root, String name) throws IOException {
        List<String> parts = cleanParts(name);
        return parts.isEmpty() ? null : inside(root, String.join("/", parts));
    }

    private static final int MAX_PATH = 4000;      // 手机上整条路径最多 4096 字节，再长的根本建不出来

    /** 路径拆成一段一段的安全名字，空的、「.」和「..」不要。长得离谱的（故意套几万层）直接拒绝，免得耗光内存。 */
    private static List<String> cleanParts(String name) throws IOException {
        List<String> out = new ArrayList<>();
        if (name == null) return out;
        int length = 0;
        for (String part : name.replace('\\', '/').split("/")) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) continue;
            String c = cleanName(part);
            if (c.isEmpty()) continue;
            out.add(c);
            length += c.length() + 1;
            if (length > MAX_PATH) throw new IOException(L.t("无法创建文件夹：") + out.get(0));
        }
        return out;
    }

    private static File inside(File root, String path) throws IOException {
        File f = new File(root, path);
        String rc = root.getCanonicalPath();
        String fc = f.getCanonicalPath();
        if (!fc.startsWith(rc + File.separator)) return null;
        return f;
    }

    /**
     * 解压时给每一项安排位置，和 resolve 一样安全，而且不会互相覆盖。
     * 压缩包里不同的名字，到手机上可能变成一样的（? 和 * 都换成 _、只差大小写、太长被截短、
     * 本来就有两个同名的，或者文件和文件夹同名）：后来的改成「名字 (2).后缀」，一个都不丢。
     */
    static final class Names {
        private final File root;
        private final java.util.Set<String> used = new java.util.HashSet<>();           // 用掉的位置（小写）
        private final java.util.Map<String, String> dirs = new java.util.HashMap<>();    // 压缩包里的文件夹（小写）→ 实际的位置
        private final java.util.Map<String, Integer> next = new java.util.HashMap<>();   // 撞名时下一个编号，重名很多时也快

        /** root 是这次解压新建的文件夹。 */
        Names(File root) {
            this.root = root;
        }

        /** 这一项该放哪；名字里没有能用的部分就返回 null。文件每次都给新位置，同一个文件夹始终是同一个位置。 */
        File place(String name, boolean dir) throws IOException {
            List<String> parts = cleanParts(name);
            if (parts.isEmpty()) return null;
            int folders = dir ? parts.size() : parts.size() - 1;
            String asked = "", at = "";
            for (int i = 0; i < folders; i++) {
                asked += key(parts.get(i)) + "/";
                String d = dirs.get(asked);
                if (d == null) {
                    d = free(at, parts.get(i), true);
                    dirs.put(asked, d);
                }
                at = d + "/";
            }
            return inside(root, dir ? at : free(at, parts.get(folders), false));
        }

        private String free(String at, String name, boolean dir) {
            String path = at + name, k = key(path);
            if (used.contains(k)) {
                int dot = dir ? -1 : name.lastIndexOf('.');
                String base = dot > 0 ? name.substring(0, dot) : name, ext = dot > 0 ? name.substring(dot) : "";
                int i = next.getOrDefault(k, 2);
                String p;
                do {
                    p = at + base + " (" + i++ + ")" + ext;
                } while (used.contains(key(p)));
                next.put(k, i);
                path = p;
            }
            used.add(key(path));
            return path;
        }

        /** 手机存储不分大小写，é 这类字的两种写法也算同一个。 */
        private static String key(String s) {
            return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        }
    }

    private static final long NO_DATE = 315_705_600_000L;      // 1980-01-03：zip 没记日期时常写成 1980-01-01

    /** 解压出来的文件用压缩包里记的日期；没记就不动。改不了也不影响解压。 */
    static void keepTime(File f, long time) {
        if (time > NO_DATE) f.setLastModified(time);
    }

    private static final Pattern APK_TAIL = Pattern.compile("(?i)^(.+\\.apk)\\.\\d{1,2}$");

    /** 微信会把 xxx.apk 改名成 xxx.apk.1（防止直接安装）：还原成本来的名字。别的名字不动。 */
    static String realName(String name) {
        Matcher m = APK_TAIL.matcher(name);
        return m.matches() ? m.group(1) : name;
    }

    /** 替换安卓存储不允许的字符，并控制文件名长度。 */
    static String cleanName(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch < 32 || "\"*:<>?|/\\".indexOf(ch) >= 0) b.append('_');
            else b.append(ch);
        }
        String r = b.toString();
        while (r.getBytes(StandardCharsets.UTF_8).length > 240) {
            int dot = r.lastIndexOf('.');
            if (dot > 0 && r.length() - dot <= 10) {
                r = r.substring(0, dot - 1) + r.substring(dot);
            } else {
                r = r.substring(0, r.length() - 1);
            }
        }
        return r;
    }

    static void ensureParent(File dst) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException(L.t("无法创建文件夹：") + parent.getName());
        }
    }

    static void writeTo(InputStream in, File dst, Progress p) throws IOException {
        ensureParent(dst);
        byte[] buf = new byte[64 * 1024];
        boolean ok = false;
        try (OutputStream o = new FileOutputStream(dst)) {
            int r;
            while ((r = in.read(buf)) != -1) {
                if (p.cancelled()) throw new CancelledException();
                o.write(buf, 0, r);
                p.onBytes(r);
            }
            ok = true;
        } finally {
            if (!ok) dst.delete();      // 只写了一半的不留，免得以为是好的
        }
    }

    static int readFully(InputStream in, byte[] b) throws IOException {
        int n = 0;
        while (n < b.length) {
            int r = in.read(b, n, b.length - n);
            if (r < 0) break;
            n += r;
        }
        return n;
    }

    private static boolean sig(byte[] h, int n, int... s) {
        if (n < s.length) return false;
        for (int i = 0; i < s.length; i++) if ((h[i] & 0xFF) != s[i]) return false;
        return true;
    }

    private static boolean isUstar(byte[] h, int n) {
        return n >= 262 && h[257] == 'u' && h[258] == 's' && h[259] == 't' && h[260] == 'a' && h[261] == 'r';
    }

    static CancelledException findCancel(Throwable t) {
        for (int i = 0; t != null && i < 10; i++, t = t.getCause()) {
            if (t instanceof CancelledException) return (CancelledException) t;
            // 解到一半启封被划掉：线程被打断，读 7z 时会报这个，也算取消
            if (t instanceof java.nio.channels.ClosedByInterruptException) return new CancelledException();
        }
        return null;
    }

    static boolean isNoSpace(Throwable t) {
        for (int i = 0; t != null && i < 10; i++, t = t.getCause()) {
            String m = t.getMessage();
            if (m != null && (m.contains("ENOSPC") || m.contains("No space left"))) return true;
        }
        return false;
    }

    static boolean isMemoryLimit(Throwable t) {
        for (int i = 0; t != null && i < 10; i++, t = t.getCause()) {
            if (t.getClass().getSimpleName().contains("MemoryLimit")) return true;
        }
        return false;
    }
}

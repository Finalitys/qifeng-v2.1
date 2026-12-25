package com.jieyahe.app;

import static org.junit.Assert.*;

import net.lingala.zip4j.io.outputstream.ZipOutputStream;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 解压和压缩：各种格式、只解压选中的、密码、防止解压到外面。 */
public class ArchivesTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    static final String[] NAMES = {"one.txt", "dir/two.txt", "dir/sub/three.txt"};

    private File makeZip(File dir) throws Exception {
        File f = new File(dir, "t.zip");
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(f))) {
            for (String n : NAMES) {
                z.putNextEntry(new java.util.zip.ZipEntry(n));
                z.write(n.getBytes());
                z.closeEntry();
            }
        }
        return f;
    }

    private File make7z(File dir) throws Exception {
        File f = new File(dir, "t.7z");
        try (SevenZOutputFile o = new SevenZOutputFile(f)) {
            for (String n : NAMES) {
                SevenZArchiveEntry e = new SevenZArchiveEntry();
                e.setName(n);
                e.setSize(n.length());
                o.putArchiveEntry(e);
                o.write(n.getBytes());
                o.closeArchiveEntry();
            }
        }
        return f;
    }

    private File makeTgz(File dir) throws Exception {
        File f = new File(dir, "t.tar.gz");
        try (TarArchiveOutputStream o = new TarArchiveOutputStream(new GzipCompressorOutputStream(new FileOutputStream(f)))) {
            for (String n : NAMES) {
                TarArchiveEntry e = new TarArchiveEntry(n);
                e.setSize(n.length());
                o.putArchiveEntry(e);
                o.write(n.getBytes());
                o.closeArchiveEntry();
            }
        }
        return f;
    }

    private List<File> allFormats() throws Exception {
        File dir = tmp.newFolder("arc");
        return Arrays.asList(makeZip(dir), make7z(dir), makeTgz(dir));
    }

    private static void extract(File arc, File out, java.util.function.Predicate<String> only, char[] pw) throws Exception {
        try (Archives.Engine e = Archives.open(arc, arc.getName(), Archives.detect(arc, arc.getName()), pw)) {
            e.only = only;
            e.extract(out, TestFiles.GO);
        }
    }

    @Test
    public void detectsFormats() throws Exception {
        File dir = tmp.newFolder();
        assertEquals(Archives.Kind.ZIP, Archives.detect(makeZip(dir), "t.zip"));
        assertEquals(Archives.Kind.SEVEN_Z, Archives.detect(make7z(dir), "t.7z"));
        assertEquals(Archives.Kind.UNKNOWN, Archives.detect(TestFiles.write(new File(dir, "a.txt"), "hello".getBytes()), "a.txt"));
    }

    @Test
    public void extractsEverything() throws Exception {
        for (File arc : allFormats()) {
            File out = tmp.newFolder("full_" + arc.getName());
            extract(arc, out, null, null);
            for (String n : NAMES) assertEquals(arc.getName() + " " + n, n, TestFiles.read(new File(out, n)));
        }
    }

    @Test
    public void extractsOnlySelected() throws Exception {
        Set<String> only = new HashSet<>(Arrays.asList("dir/two.txt", "dir/sub/three.txt"));
        for (File arc : allFormats()) {
            File out = tmp.newFolder("sel_" + arc.getName());
            extract(arc, out, only::contains, null);
            assertFalse(arc.getName(), new File(out, "one.txt").exists());
            assertTrue(arc.getName(), new File(out, "dir/two.txt").isFile());
            assertTrue(arc.getName(), new File(out, "dir/sub/three.txt").isFile());
        }
    }

    @Test
    public void previewExtractsJustOneFile() throws Exception {
        for (File arc : allFormats()) {
            File out = tmp.newFolder("one_" + arc.getName());
            extract(arc, out, "dir/sub/three.txt"::equals, null);
            assertEquals(arc.getName(), 1, out.list().length);
            assertEquals("dir/sub/three.txt", TestFiles.read(Archives.resolve(out, "dir/sub/three.txt")));
        }
    }

    @Test
    public void neverWritesOutsideTheFolder() throws Exception {
        File out = tmp.newFolder("out");
        for (String bad : new String[]{"../evil.txt", "../../a/../evil.txt", "/etc/evil.txt", "..\\..\\evil.txt"}) {
            File r = Archives.resolve(out, bad);
            assertTrue(bad + " 必须留在输出文件夹里", r == null || inside(out, r));
        }
        assertNull("全是 .. 的名字不解压", Archives.resolve(out, "../.."));

        // 真的压缩包里带 ../
        File zip = new File(tmp.getRoot(), "evil.zip");
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(zip))) {
            z.putNextEntry(new java.util.zip.ZipEntry("../../escaped.txt"));
            z.write("x".getBytes());
            z.closeEntry();
        }
        File out2 = tmp.newFolder("out2");
        extract(zip, out2, null, null);
        assertFalse("不能跑到外面", new File(tmp.getRoot(), "escaped.txt").exists());
        assertFalse("不能跑到外面", new File(tmp.getRoot().getParentFile(), "escaped.txt").exists());
    }

    private static boolean inside(File root, File f) throws Exception {
        return f.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator);
    }

    @Test
    public void passwordZip() throws Exception {
        File zip = new File(tmp.getRoot(), "pw.zip");
        ZipParameters zp = new ZipParameters();
        zp.setEncryptFiles(true);
        zp.setEncryptionMethod(EncryptionMethod.AES);
        zp.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
        zp.setFileNameInZip("secret.txt");
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip), "right".toCharArray())) {
            z.putNextEntry(zp);
            z.write("top secret".getBytes());
            z.closeEntry();
        }
        try {
            extract(zip, tmp.newFolder("nopw"), null, null);
            fail("没密码应该要密码");
        } catch (Archives.NeedPasswordException expected) {
            assertFalse(expected.wrong);
        }
        try {
            extract(zip, tmp.newFolder("badpw"), null, "wrong".toCharArray());
            fail("密码错了应该提示");
        } catch (Archives.NeedPasswordException expected) {
            assertTrue(expected.wrong);
        }
        File ok = tmp.newFolder("okpw");
        extract(zip, ok, null, "right".toCharArray());
        assertEquals("top secret", TestFiles.read(new File(ok, "secret.txt")));
    }

    /** 压缩成 zip / 7z，再用启封自己解开，内容一模一样。 */
    @Test
    public void compressRoundTrip() throws Exception {
        File src = tmp.newFolder("src");
        TestFiles.write(new File(src, "a.bin"), TestFiles.random(300_000, 1));
        TestFiles.write(new File(src, "sub/b.txt"), "你好".getBytes("UTF-8"));
        new File(src, "empty").mkdirs();
        List<File> in = new ArrayList<>(Arrays.asList(src.listFiles()));

        File zip = new File(tmp.getRoot(), "c.zip");
        FileOps.zip(in, zip, null, TestFiles.GO);
        File sz = new File(tmp.getRoot(), "c.7z");
        FileOps.sevenZ(in, sz, TestFiles.GO);
        File zpw = new File(tmp.getRoot(), "cpw.zip");
        FileOps.zip(in, zpw, "pw".toCharArray(), TestFiles.GO);

        for (File arc : new File[]{zip, sz, zpw}) {
            File out = tmp.newFolder("rt_" + arc.getName());
            extract(arc, out, null, arc == zpw ? "pw".toCharArray() : null);
            assertArrayEquals(arc.getName(), TestFiles.random(300_000, 1), java.nio.file.Files.readAllBytes(new File(out, "a.bin").toPath()));
            assertEquals(arc.getName(), "你好", new String(java.nio.file.Files.readAllBytes(new File(out, "sub/b.txt").toPath()), "UTF-8"));
            assertTrue(arc.getName() + " 空文件夹也留着", new File(out, "empty").isDirectory());
        }
        assertEquals(Archives.Kind.SEVEN_Z, Archives.detect(sz, sz.getName()));
    }

    @Test
    public void cancelledCompressLeavesNothing() throws Exception {
        File src = tmp.newFolder("src2");
        TestFiles.write(new File(src, "a.bin"), TestFiles.random(10_000, 2));
        for (String n : new String[]{"x.zip", "x.7z"}) {
            File out = new File(tmp.getRoot(), n);
            try {
                if (n.endsWith(".7z")) FileOps.sevenZ(Arrays.asList(src), out, TestFiles.STOP);
                else FileOps.zip(Arrays.asList(src), out, null, TestFiles.STOP);
                fail("应该取消");
            } catch (Archives.CancelledException expected) {
                assertFalse(n + " 取消后不留半截文件", out.exists());
            }
        }
    }

    /** 解 7z 到一半启封被划掉（线程被打断），要当成取消，才会清掉半截文件夹。 */
    @Test(timeout = 20_000)
    public void interruptedCountsAsCancel() throws Exception {
        File src = TestFiles.write(new File(tmp.newFolder(), "a.bin"), TestFiles.random(3_000_000, 5));
        File arc = new File(tmp.getRoot(), "i.7z");
        FileOps.sevenZ(Arrays.asList(src), arc, TestFiles.GO);
        File out = tmp.newFolder("iout");
        Throwable[] got = {null};
        Thread t = new Thread(() -> {
            try (Archives.Engine e = Archives.open(arc, "i.7z", Archives.Kind.SEVEN_Z, null)) {
                e.extract(out, new Archives.Progress() {
                    public boolean cancelled() { return false; }
                    public void onFile(String n) { Thread.currentThread().interrupt(); }
                    public void onBytes(long n) {}
                });
            } catch (Throwable x) {
                got[0] = x;
            }
        });
        t.start();
        t.join();
        assertNotNull("应该被打断", got[0]);
        assertNotNull("要算作取消，实际是 " + got[0], Archives.findCancel(got[0]));
        assertNull("普通错误不能算取消", Archives.findCancel(new java.io.IOException("坏了")));
    }

    @Test
    public void wechatApkName() {
        assertEquals("启封-v3.0.apk", Archives.realName("启封-v3.0.apk.1"));
        assertEquals("a.APK", Archives.realName("a.APK.12"));
        for (String n : new String[]{"a.apk", "a.zip", "a.7z.001", "a.apk.zip", ".apk.1", "v1.1"}) assertEquals(n, Archives.realName(n));
    }

    @Test
    public void findsPublicFolder() {
        assertEquals("Download/WeiXin/a.zip", FileOps.storagePath("/storage/emulated/0/Download/WeiXin/a.zip", "0"));
        assertEquals("Download/a.zip", FileOps.storagePath("/data/media/0/Download/a.zip", "0"));
        assertEquals("Download/a.zip", FileOps.storagePath("/mnt/user/0/emulated/0/Download/a.zip", "0"));
        for (String bad : new String[]{
                "/storage/emulated/0/Android/data/com.tencent.mm/MicroMsg/Download/a.apk.1",   // 微信私有的
                "/data/data/com.jieyahe.app/files/crash/x.txt",                                // 启封自己的
                "/storage/emulated/999/Download/a.zip",                                        // 微信分身
                "/storage/emulated/0/Download/../../x", "pipe:[123]", "/storage/emulated/0/"}) {
            assertNull(bad, FileOps.storagePath(bad, "0"));
        }
        assertNull(FileOps.storagePath(null, "0"));
        assertNull(FileOps.storagePath("/storage/emulated/0/a", "sdcard"));
    }

    @Test
    public void splitNames() {
        assertTrue(Archives.isSplitName("movie.part1.rar"));
        assertTrue(Archives.isSplitName("movie.7z.001"));
        assertFalse(Archives.isSplitName("movie.rar"));
        assertEquals("movie", Archives.baseName("movie.tar.gz"));
    }
}

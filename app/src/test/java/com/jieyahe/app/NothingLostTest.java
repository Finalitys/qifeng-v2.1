package com.jieyahe.app;

import static org.junit.Assert.*;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipParameters;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** 说「解压好了」「压缩好了」，就得一个文件都不少，日期也不能变。 */
public class NothingLostTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    static final long T2017 = 1_500_000_000_000L;

    /** 名字、内容一对一对地给，按顺序写进 tar。 */
    private static byte[] tar(String... nameAndText) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (TarArchiveOutputStream o = new TarArchiveOutputStream(b, "UTF-8")) {
            o.setLongFileMode(TarArchiveOutputStream.LONGFILE_GNU);
            for (int i = 0; i < nameAndText.length; i += 2) {
                byte[] text = nameAndText[i + 1].getBytes("UTF-8");
                TarArchiveEntry e = new TarArchiveEntry(nameAndText[i]);
                e.setSize(text.length);
                e.setModTime(T2017);
                o.putArchiveEntry(e);
                o.write(text);
                o.closeArchiveEntry();
            }
        }
        return b.toByteArray();
    }

    private Batch.Job extract(File arc) throws IOException {
        Batch.Job j = new Batch.Job(arc, tmp.newFolder());
        Batch.run(Collections.singletonList(j), null, d -> 1L << 40, TestFiles.GO, (i, job, total) -> {});
        return j;
    }

    private static Map<String, String> read(File dir) throws IOException {
        Map<String, String> m = new TreeMap<>();
        read(dir, "", m);
        return m;
    }

    private static void read(File dir, String at, Map<String, String> m) throws IOException {
        for (File f : dir.listFiles()) {
            if (f.isDirectory()) read(f, at + f.getName() + "/", m);
            else m.put(at + f.getName(), TestFiles.read(f));
        }
    }

    /** 解压后的文件：{名字, 内容, 名字, 内容……}。 */
    private void check(String[] in, String... want) throws Exception {
        Batch.Job j = extract(TestFiles.write(new File(tmp.newFolder(), "t.tar"), tar(in)));
        assertEquals(String.valueOf(j.error), Batch.State.OK, j.state);
        Map<String, String> w = new TreeMap<>();
        for (int i = 0; i < want.length; i += 2) w.put(want[i], want[i + 1]);
        assertEquals(w, read(j.out));
        assertEquals("告诉用户的个数，要和实际的一样", w.size(), j.files);
    }

    @Test
    public void namesThatBecomeTheSameAreAllKept() throws Exception {
        check(new String[]{"为什么?.mp3", "1", "为什么*.mp3", "2", "为什么_.mp3", "3"},
                "为什么_.mp3", "1", "为什么_ (2).mp3", "2", "为什么_ (3).mp3", "3");
        check(new String[]{"x.txt", "old", "x.txt", "new"}, "x.txt", "old", "x (2).txt", "new");
        check(new String[]{"README.txt", "big", "readme.txt", "small"}, "README.txt", "big", "readme (2).txt", "small");
        // 自动起的新名字，后面又真有一个文件叫这个
        check(new String[]{"a", "1", "a", "2", "a (2)", "3"}, "a", "1", "a (2)", "2", "a (2) (2)", "3");
        // 没撞名的，名字一点都不变
        check(new String[]{"d/x.txt", "1", "e/x.txt", "2", "x.txt", "3"}, "d/x.txt", "1", "e/x.txt", "2", "x.txt", "3");
    }

    @Test
    public void longNamesDifferingOnlyAtTheEndAreAllKept() throws Exception {
        String s = new String(new char[90]).replace("\0", "字");     // 270 字节，超过手机的上限，会被截短
        Batch.Job j = extract(TestFiles.write(new File(tmp.newFolder(), "t.tar"), tar(s + "1.txt", "1", s + "2.txt", "2")));
        assertEquals(Batch.State.OK, j.state);
        Map<String, String> m = read(j.out);
        assertEquals(2, m.size());
        assertTrue(m.containsValue("1") && m.containsValue("2"));
        for (String n : m.keySet()) assertTrue(n.getBytes("UTF-8").length <= 255);
    }

    @Test
    public void fileAndFolderWithTheSameName() throws Exception {
        check(new String[]{"data", "file", "data/x.txt", "1", "data/y.txt", "2"},
                "data", "file", "data (2)/x.txt", "1", "data (2)/y.txt", "2");
        check(new String[]{"data/x.txt", "1", "data", "file", "data/y.txt", "2"},
                "data/x.txt", "1", "data (2)", "file", "data/y.txt", "2");
    }

    @Test
    public void sameNamesInZipAnd7z() throws Exception {
        File zip = new File(tmp.getRoot(), "t.zip"), seven = new File(tmp.getRoot(), "t.7z");
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(zip))) {
            for (String n : new String[]{"a?.txt", "a*.txt"}) {
                z.putNextEntry(new java.util.zip.ZipEntry(n));
                z.write(n.getBytes());
                z.closeEntry();
            }
        }
        try (org.apache.commons.compress.archivers.sevenz.SevenZOutputFile o =
                     new org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(seven)) {
            for (String n : new String[]{"a?.txt", "a*.txt"}) {
                org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry e =
                        new org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry();
                e.setName(n);
                o.putArchiveEntry(e);
                o.write(n.getBytes());
                o.closeArchiveEntry();
            }
        }
        Map<String, String> want = new TreeMap<>();
        want.put("a_.txt", "a?.txt");
        want.put("a_ (2).txt", "a*.txt");
        for (File f : new File[]{zip, seven}) {
            Batch.Job j = extract(f);
            assertEquals(Batch.State.OK, j.state);
            assertEquals(f.getName(), want, read(j.out));
        }
    }

    // ---------- 恶意压缩包 ----------

    /** 用各种怪名字拼路径：排出来的位置必须都在解压文件夹里面，而且没有两个文件在同一个位置。 */
    @Test
    public void evilNamesStayInsideAndNeverCollide() throws Exception {
        File root = tmp.newFolder("out");
        String[] pieces = {"..", ".", "...", "", " ", ".. ", "a", "A", "a?", "a*", "C:", "~", "a (2)", "%2e%2e",
                "\u202e", "a\0b", "\u00e9", "e\u0301", ".origin", "x.txt"};
        java.util.Random r = new java.util.Random(5);
        Archives.Names names = new Archives.Names(root);
        java.util.Set<String> seen = new java.util.HashSet<>();
        String inside = root.getCanonicalPath() + File.separator;
        int placed = 0;
        for (int i = 0; i < 3_000; i++) {
            StringBuilder b = new StringBuilder(r.nextInt(4) == 0 ? "/" : "");
            for (int n = 1 + r.nextInt(6); n > 0; n--) b.append(pieces[r.nextInt(pieces.length)]).append(n == 1 ? "" : r.nextBoolean() ? "/" : "\\");
            File f;
            try {
                f = names.place(b.toString(), false);
            } catch (IOException e) {      // 电脑上（Windows）有些怪名字直接不让用，拒绝了也是安全的
                continue;
            }
            if (f == null) continue;
            placed++;
            assertTrue(b.toString(), f.getCanonicalPath().startsWith(inside));
            for (File up = f; !up.equals(root); up = up.getParentFile()) assertNotEquals(b.toString(), "..", up.getName());
            assertTrue("位置重复了：" + f, seen.add(f.getPath().toLowerCase(java.util.Locale.ROOT)));
        }
        assertTrue("只排好了 " + placed, placed > 800);
    }

    /** 故意套几万层的路径：马上拒绝，不能卡住或者耗光内存。 */
    @Test(timeout = 20_000)
    public void absurdlyLongPathIsRejected() throws Exception {
        for (int levels : new int[]{3_000, 32_000}) {
            String path = new String(new char[levels]).replace("\0", "a/") + "x";
            for (int i = 0; i < 100; i++) {
                try {
                    new Archives.Names(tmp.getRoot()).place(path, false);
                    fail();
                } catch (IOException e) {
                    assertTrue(MainActivity.describe(e).startsWith("无法创建文件夹"));
                }
            }
        }
    }

    // ---------- 日期 ----------

    private static void assert2017(File f) {
        assertTrue(f.getPath(), f.isFile());
        assertEquals(f.getName() + " 的日期变了", T2017, f.lastModified(), 2000);     // zip 只精确到 2 秒
    }

    @Test
    public void datesAreKept() throws Exception {
        File src = TestFiles.write(tmp.getRoot(), "s/a.txt");
        assertTrue(src.setLastModified(T2017));
        File zip = new File(tmp.getRoot(), "z.zip"), locked = new File(tmp.getRoot(), "l.zip"), seven = new File(tmp.getRoot(), "s.7z");
        FileOps.zip(Collections.singletonList(src), zip, null, TestFiles.GO);
        FileOps.zip(Collections.singletonList(src), locked, "pw".toCharArray(), TestFiles.GO);
        FileOps.sevenZ(Collections.singletonList(src), seven, TestFiles.GO);
        File tar = TestFiles.write(new File(tmp.getRoot(), "t.tar"), tar("a.txt", "x"));
        for (File f : new File[]{zip, seven, tar}) assert2017(new File(extract(f).out, "a.txt"));
        Batch.Job j = new Batch.Job(locked, tmp.newFolder());
        Batch.run(Collections.singletonList(j), "pw".toCharArray(), d -> 1L << 40, TestFiles.GO, (i, job, total) -> {});
        assert2017(new File(j.out, "a.txt"));

        GzipParameters p = new GzipParameters();
        p.setModificationTime(T2017 / 1000);
        File gz = new File(tmp.getRoot(), "a.txt.gz");
        try (OutputStream o = new GzipCompressorOutputStream(new FileOutputStream(gz), p)) {
            o.write(1);
        }
        assert2017(new File(extract(gz).out, "a.txt"));
    }

    /** 有的包没写日期：保持现在的时间，不能变成 1970 或 1980 年。 */
    @Test
    public void noDateMeansNow() throws Exception {
        File seven = new File(tmp.getRoot(), "n.7z"), gz = new File(tmp.getRoot(), "n.txt.gz"), tar = new File(tmp.getRoot(), "n.tar");
        try (org.apache.commons.compress.archivers.sevenz.SevenZOutputFile o =
                     new org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(seven)) {
            org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry e =
                    new org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry();
            e.setName("n.txt");
            o.putArchiveEntry(e);
            o.write(1);
            o.closeArchiveEntry();
        }
        try (OutputStream o = new java.util.zip.GZIPOutputStream(new FileOutputStream(gz))) {
            o.write(1);
        }
        try (TarArchiveOutputStream o = new TarArchiveOutputStream(new FileOutputStream(tar))) {
            TarArchiveEntry e = new TarArchiveEntry("n.txt");
            e.setModTime(0);
            o.putArchiveEntry(e);
            o.closeArchiveEntry();
        }
        long now = System.currentTimeMillis();
        for (File f : new File[]{seven, gz, tar}) {
            assertEquals(f.getName(), now, new File(extract(f).out, "n.txt").lastModified(), 60_000);
        }
    }

    // ---------- 套得太深 ----------

    @Test
    public void tooDeepToCompressIsAnError() throws Exception {
        File src = tmp.newFolder("d"), f = src;
        for (int i = 0; i < 70; i++) f = new File(f, "x");
        TestFiles.write(new File(f, "deep.txt"), new byte[]{1});
        TestFiles.write(new File(src, "top.txt"), new byte[]{1});
        for (boolean seven : new boolean[]{false, true}) {
            File out = new File(tmp.getRoot(), seven ? "o.7z" : "o.zip");
            try {
                if (seven) FileOps.sevenZ(Collections.singletonList(src), out, TestFiles.GO);
                else FileOps.zip(Collections.singletonList(src), out, null, TestFiles.GO);
                fail("漏了文件必须报错，不然用户以为压好了就把原来的删掉");
            } catch (IOException e) {
                assertTrue(MainActivity.describeOp(e), MainActivity.describeOp(e).contains("太深"));
            }
            assertFalse("不留不全的压缩包", out.exists());
        }
    }

    // ---------- 坏掉的 tar.bz2 ----------

    /** 每次弄坏 1 位：要么发现坏了，要么内容全对，不能说成功却少了文件。 */
    @Test
    public void damagedCompressedTarIsNeverCalledGood() throws Exception {
        byte[] t = tar("a.txt", new String(new char[600]).replace("\0", "hello"), "b.txt", "second", "c.txt", "last");
        ByteArrayOutputStream b = new ByteArrayOutputStream(), g = new ByteArrayOutputStream();
        try (OutputStream o = new BZip2CompressorOutputStream(b)) {
            o.write(t);
        }
        try (OutputStream o = new GzipCompressorOutputStream(g)) {
            o.write(t);
        }
        File dir = tmp.newFolder();
        int found = 0;
        for (byte[] whole : new byte[][]{b.toByteArray(), g.toByteArray()}) {
            String name = (whole[0] & 0xFF) == 0x1F ? "t.tar.gz" : "t.tar.bz2";
            Map<String, String> good = read(extract(TestFiles.write(new File(dir, name), whole)).out);
            assertEquals(3, good.size());
            for (int bit = 0; bit < whole.length * 8; bit++) {
                byte[] bad = whole.clone();
                bad[bit / 8] ^= (byte) (1 << bit % 8);
                Batch.Job j = new Batch.Job(TestFiles.write(new File(dir, name), bad), dir);
                Batch.run(Collections.singletonList(j), null, d -> 1L << 40, TestFiles.GO, (i, job, total) -> {});
                if (j.state == Batch.State.OK) {
                    assertTrue(name + " 第 " + bit + " 位坏了却说成功", good.equals(read(j.out)));
                    FileOps.deleteRecursive(j.out);
                } else {
                    found++;
                }
            }
        }
        assertTrue(found > 1000);
    }

    // ---------- 干到一半被划掉 ----------

    /** 启封被划掉后后台线程已经停了，再刷新文件列表不能闪退。 */
    @Test
    public void workAfterCloseIsIgnored() throws Exception {
        java.util.concurrent.ExecutorService e = MainActivity.workers(1);
        java.util.concurrent.atomic.AtomicInteger ran = new java.util.concurrent.atomic.AtomicInteger();
        for (int i = 0; i < 100; i++) e.execute(ran::incrementAndGet);
        e.submit(() -> {}).get();
        assertEquals("没关的时候一件都不能少做", 100, ran.get());
        e.shutdownNow();
        e.execute(ran::incrementAndGet);      // 以前这里会抛 RejectedExecutionException
        assertEquals(100, ran.get());
    }
}

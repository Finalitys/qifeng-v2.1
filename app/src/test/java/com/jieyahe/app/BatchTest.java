package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 批量解压：各放各的文件夹、一个坏了不影响别的、密码、取消、空间不够、压缩炸弹。 */
public class BatchTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private File dir;
    static final long PLENTY = 1L << 50;

    @Before
    public void setUp() throws Exception {
        dir = tmp.newFolder("in");
    }

    private File zip(String name, String pw) throws Exception {
        File src = TestFiles.write(new File(tmp.newFolder(), "a.txt"), name.getBytes("UTF-8"));
        File out = new File(dir, name);
        FileOps.zip(Collections.singletonList(src), out, pw == null ? null : pw.toCharArray(), TestFiles.GO);
        return out;
    }

    private static File zeros(File f, long size) throws Exception {
        byte[] b = new byte[1 << 20];
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) {
            z.setLevel(1);
            z.putNextEntry(new ZipEntry("zero.bin"));
            for (long n = 0; n < size; n += b.length) z.write(b);
            z.closeEntry();
        }
        return f;
    }

    private static List<Batch.Job> jobs(File root, File... fs) {
        List<Batch.Job> l = new ArrayList<>();
        for (File f : fs) l.add(new Batch.Job(f, root));
        return l;
    }

    private static void run(List<Batch.Job> jobs, String pw) {
        Batch.run(jobs, pw == null ? null : pw.toCharArray(), d -> PLENTY, TestFiles.GO, (i, j, t) -> {});
    }

    @Test
    public void picksArchivesOnce() throws Exception {
        List<File> in = new ArrayList<>();
        for (String n : new String[]{"b.zip", "photo.jpg", "m.part2.rar", "m.part1.rar", "m.part3.rar", "s.7z.002", "s.7z.001"}) {
            in.add(TestFiles.write(new File(dir, n), new byte[]{1}));
        }
        File folder = new File(dir, "folder.zip");
        assertTrue(folder.mkdir());
        in.add(folder);
        List<String> names = new ArrayList<>();
        for (File f : Batch.plan(in)) names.add(f.getName());
        assertEquals("同一套分卷只算一个，照片和文件夹不算", Arrays.asList("b.zip", "m.part1.rar", "s.7z.001"), names);
    }

    @Test
    public void oneBadDoesNotStopTheRest() throws Exception {
        File bad = TestFiles.write(new File(dir, "bad.zip"), "这不是压缩包".getBytes("UTF-8"));
        File root = tmp.newFolder("out");
        List<Batch.Job> l = jobs(root, zip("a.zip", null), bad, zip("锁.zip", "right"), zip("c.zip", null));
        run(l, null);
        assertEquals(Batch.State.OK, l.get(0).state);
        assertEquals(Batch.State.FAILED, l.get(1).state);
        assertEquals(Batch.State.NEED_PASSWORD, l.get(2).state);
        assertEquals(Batch.State.OK, l.get(3).state);
        assertEquals("a.zip", TestFiles.read(new File(root, "a/a.txt")));
        assertEquals("c.zip", TestFiles.read(new File(root, "c/a.txt")));
        assertEquals("没成功的不留文件夹", 2, root.list().length);
    }

    @Test
    public void neverOverwrites() throws Exception {
        File root = tmp.newFolder("out");
        TestFiles.write(new File(root, "a/mine.txt"), "我的".getBytes("UTF-8"));
        List<Batch.Job> l = jobs(root, zip("a.zip", null));
        run(l, null);
        assertEquals("a (2)", l.get(0).out.getName());
        assertEquals("原来的文件夹不动", 1, new File(root, "a").list().length);
    }

    @Test
    public void password() throws Exception {
        File root = tmp.newFolder("out");
        File a = zip("a.zip", "right"), b = zip("b.zip", "right"), c = zip("c.zip", "other");
        List<Batch.Job> l = jobs(root, a, b, c);
        run(l, "right");
        assertEquals(Batch.State.OK, l.get(0).state);
        assertEquals("同一个密码能接着用", Batch.State.OK, l.get(1).state);
        assertEquals(Batch.State.WRONG_PASSWORD, l.get(2).state);
        assertEquals(2, root.list().length);
    }

    @Test
    public void cancel() throws Exception {
        File root = tmp.newFolder("out");
        List<Batch.Job> l = jobs(root, zip("a.zip", null), zip("b.zip", null), zip("c.zip", null));
        boolean[] stop = {false};
        Archives.Progress p = new Archives.Progress() {
            public boolean cancelled() { return stop[0]; }
            public void onFile(String n) {}
            public void onBytes(long n) {}
        };
        Batch.run(l, null, d -> PLENTY, p, (i, j, t) -> stop[0] = i == 1);
        assertEquals("取消前解好的留着", Batch.State.OK, l.get(0).state);
        assertEquals(Batch.State.CANCELLED, l.get(1).state);
        assertEquals(Batch.State.WAITING, l.get(2).state);
        assertArrayEquals(new String[]{"a"}, root.list());
    }

    @Test
    public void notEnoughSpace() throws Exception {
        File root = tmp.newFolder("out");
        File big = zeros(new File(dir, "big.zip"), 40L << 20);
        List<Batch.Job> l = jobs(root, big, zip("small.zip", null));
        Batch.run(l, null, d -> MainActivity.KEEP_FREE + 1000, TestFiles.GO, (i, j, t) -> {});
        assertEquals("一开始就放不下", Batch.State.NO_SPACE, l.get(0).state);
        assertEquals("小的还能解", Batch.State.OK, l.get(1).state);

        File root2 = tmp.newFolder("out2");
        long[] free = {PLENTY};
        List<Batch.Job> m = jobs(root2, big, zip("after.zip", null));
        Batch.run(m, null, d -> free[0], TestFiles.GO, (i, j, t) -> free[0] = 1000);
        assertEquals("解到一半快满了", Batch.State.NO_SPACE, m.get(0).state);
        assertEquals("后面的不再试", Batch.State.WAITING, m.get(1).state);
        assertEquals("解出来的一半删掉", 0, root2.list().length);
    }

    @Test
    public void bombIsSkipped() throws Exception {
        File root = tmp.newFolder("out");
        List<Batch.Job> l = jobs(root, zeros(new File(dir, "bomb.zip"), MainActivity.BOMB_MIN), zip("ok.zip", null));
        run(l, null);
        assertEquals(Batch.State.SUSPICIOUS, l.get(0).state);
        assertEquals(Batch.State.OK, l.get(1).state);
        assertArrayEquals(new String[]{"ok"}, root.list());
    }
}

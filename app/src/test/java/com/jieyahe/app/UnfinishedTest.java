package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 上次没解完的文件夹：强行关掉后找得到，正常结束的不留记录，别的文件夹不碰。 */
public class UnfinishedTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private File log;

    @Before
    public void setUp() {
        log = new File(tmp.getRoot(), "log");
        Unfinished.ACTIVE.clear();
    }

    @Test
    public void onlyLeftoversFromLastTime() throws Exception {
        Unfinished u = new Unfinished(log);
        File a = tmp.newFolder("半截"), b = tmp.newFolder("done"), gone = new File(tmp.getRoot(), "gone"), empty = tmp.newFolder("empty");
        TestFiles.write(new File(a, "1.txt"), new byte[]{1});
        TestFiles.write(new File(b, "1.txt"), new byte[]{1});
        u.begin(a);
        u.begin(b);
        u.begin(gone);
        u.begin(empty);
        u.end(b);
        assertTrue("正在解的不算残留", u.leftovers().isEmpty());
        Unfinished.ACTIVE.clear();      // 相当于重新启动
        u = new Unfinished(log);
        assertEquals(Collections.singletonList(a), u.leftovers());
        assertFalse("空的顺手删掉", empty.exists());
        assertTrue("有内容的不自己删", new File(a, "1.txt").isFile());
        u.end(a);                       // 用户说留着
        assertTrue(u.leftovers().isEmpty());
        assertFalse("没有残留就不留记录", log.exists());
        assertTrue(b.isDirectory());
    }

    @Test
    public void brokenLogIsIgnored() throws Exception {
        TestFiles.write(log, new byte[]{0, 0, 0, 9, 0, 5, 'a'});
        assertTrue(new Unfinished(log).leftovers().isEmpty());
    }

    private static Batch.Listener noting(Unfinished u) {
        return new Batch.Listener() {
            @Override
            public void onJob(int i, Batch.Job j, long total) {}

            @Override
            public void onFolder(File out, boolean working) {
                if (working) u.begin(out);
                else u.end(out);
            }
        };
    }

    private static List<Batch.Job> job(File arc, File root) {
        List<Batch.Job> l = new ArrayList<>();
        l.add(new Batch.Job(arc, root));
        return l;
    }

    private File archive() throws Exception {
        File src = TestFiles.write(new File(tmp.newFolder(), "a.bin"), TestFiles.random(3_000_000, 7));
        File arc = new File(tmp.getRoot(), "a.zip");
        FileOps.zip(Collections.singletonList(src), arc, null, TestFiles.GO);
        return arc;
    }

    @Test
    public void normalEndLeavesNothing() throws Exception {
        File arc = archive(), root = tmp.newFolder("out");
        Unfinished u = new Unfinished(log);
        Batch.run(job(arc, root), null, d -> 1L << 50, TestFiles.GO, noting(u));
        File bad = TestFiles.write(new File(tmp.getRoot(), "bad.zip"), new byte[]{'P', 'K', 3, 4, 0, 0, 0, 0});
        Batch.run(job(bad, root), null, d -> 1L << 50, TestFiles.GO, noting(u));
        assertFalse(log.exists());
        assertTrue(Unfinished.ACTIVE.isEmpty());
        assertArrayEquals(new String[]{"a"}, root.list());
    }

    /** 真的开一个进程，解到一半直接杀掉，再看找不找得到残留。 */
    @Test(timeout = 60_000)
    public void killedHalfway() throws Exception {
        File arc = archive(), root = tmp.newFolder("out");
        ProcessBuilder pb = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", Victim.class.getName(),
                arc.getPath(), root.getPath(), log.getPath());
        pb.environment().put("CLASSPATH", System.getProperty("java.class.path"));
        pb.redirectErrorStream(true).redirectOutput(new File(tmp.getRoot(), "victim.txt"));
        assertEquals("应该是中途被杀", 9, pb.start().waitFor());
        assertEquals(Collections.singletonList(new File(root, "a").getAbsoluteFile()), new Unfinished(log).leftovers());
    }

    public static final class Victim {
        public static void main(String[] a) {
            Batch.run(job(new File(a[0]), new File(a[1])), null, d -> 1L << 50, new Archives.Progress() {
                public boolean cancelled() { return false; }
                public void onFile(String n) {}
                public void onBytes(long n) { Runtime.getRuntime().halt(9); }
            }, noting(new Unfinished(new File(a[2]))));
        }
    }
}

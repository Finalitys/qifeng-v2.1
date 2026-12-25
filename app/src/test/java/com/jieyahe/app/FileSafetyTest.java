package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** 文件不能丢，也不能留下「看着完整、其实只有一半」的文件。 */
public class FileSafetyTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** 写了一些之后取消。 */
    private static Archives.Progress stopAfter(long bytes) {
        long[] n = {0};
        return new Archives.Progress() {
            public boolean cancelled() { return n[0] >= bytes; }
            public void onFile(String s) {}
            public void onBytes(long b) { n[0] += b; }
        };
    }

    @Test
    public void cancelledCopyLeavesNothing() throws Exception {
        File src = TestFiles.write(new File(tmp.newFolder("a"), "big.bin"), TestFiles.random(1_000_000, 1));
        File dst = tmp.newFolder("b");
        TestFiles.write(new File(dst, "mine.txt"), new byte[]{1});
        try {
            FileOps.copy(src, dst, stopAfter(200_000));
            fail("应该被取消");
        } catch (Archives.CancelledException expected) {
        }
        assertArrayEquals("不留半个文件，也不碰别的", new String[]{"mine.txt"}, dst.list());
        assertEquals(1_000_000, src.length());
    }

    @Test
    public void brokenExtractLeavesNoHalfFile() throws Exception {
        File dst = new File(tmp.newFolder(), "half.bin");
        InputStream bad = new ByteArrayInputStream(new byte[100_000]) {
            @Override
            public synchronized int read(byte[] b, int off, int len) {
                int r = super.read(b, off, len);
                if (r < 0) throw new IllegalStateException("数据坏了");
                return r;
            }
        };
        try {
            Archives.writeTo(bad, dst, TestFiles.GO);
            fail();
        } catch (IllegalStateException expected) {
        }
        assertFalse("坏掉的那个不留半截", dst.exists());
    }

    @Test
    public void cancelled7zLeavesNoHalfFile() throws Exception {
        File src = TestFiles.write(new File(tmp.newFolder(), "a.bin"), TestFiles.random(1_000_000, 2));
        File arc = new File(tmp.getRoot(), "a.7z"), out = tmp.newFolder("o");
        FileOps.sevenZ(java.util.Collections.singletonList(src), arc, TestFiles.GO);
        try (Archives.Engine e = Archives.open(arc, "a.7z", Archives.Kind.SEVEN_Z, null)) {
            e.extract(out, stopAfter(200_000));
            fail("应该被取消");
        } catch (Archives.CancelledException expected) {
        }
        assertEquals(0, out.list().length);
    }

    @Test
    public void tooDeepIsAnErrorNotSilentlySkipped() throws Exception {
        File src = tmp.newFolder("d"), f = src;
        for (int i = 0; i < 70; i++) f = new File(f, "x");
        assertTrue(f.mkdirs());
        TestFiles.write(new File(f, "deep.txt"), new byte[]{1});
        File dst = tmp.newFolder("e");
        try {
            FileOps.copy(src, dst, TestFiles.GO);
            fail("复制不全必须报错，不然剪切时会把原文件删掉");
        } catch (IOException expected) {
        }
        assertEquals(0, dst.list().length);
        assertTrue(new File(f, "deep.txt").isFile());
    }

    @Test
    public void trashNeverDropsAFileBeingMovedIn() throws Exception {
        Trash t = new Trash(tmp.newFolder("bin"));
        File moving = new File(t.dir, "123_0"), old = new File(t.dir, "100_0");
        assertTrue(moving.mkdir());         // 正在往里搬：记录刚建好，文件还没到
        assertTrue(old.mkdir());
        TestFiles.write(new File(old, ".origin"), new byte[]{1});
        assertTrue(old.setLastModified(System.currentTimeMillis() - 3_600_000));
        assertEquals(0, t.list().size());
        assertTrue("刚建好的先别清", moving.isDirectory());
        assertFalse("很久以前的空记录才清", old.exists());
    }
}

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

    /** tar 没有结束标记 = 没下载完，后面的文件可能丢了：不能说成功。 */
    @Test
    public void tarWithoutEndIsBroken() throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        try (org.apache.commons.compress.archivers.tar.TarArchiveOutputStream t =
                     new org.apache.commons.compress.archivers.tar.TarArchiveOutputStream(b)) {
            org.apache.commons.compress.archivers.tar.TarArchiveEntry e =
                    new org.apache.commons.compress.archivers.tar.TarArchiveEntry("a.txt");
            e.setSize(3);
            t.putArchiveEntry(e);
            t.write(new byte[]{1, 2, 3});
            t.closeArchiveEntry();
        }
        byte[] whole = b.toByteArray();
        File ok = TestFiles.write(new File(tmp.getRoot(), "ok.tar"), whole);
        try (Archives.Engine e = Archives.open(ok, "ok.tar", Archives.Kind.TAR, null)) {
            assertEquals(1, e.list().size());
        }
        for (int n : new int[]{0, 10, 1024, 1024 + 511}) {      // 1024 = a.txt 的信息 512 + 内容占 512
            File cut = TestFiles.write(new File(tmp.getRoot(), n + ".tar"), java.util.Arrays.copyOf(whole, n));
            try (Archives.Engine e = Archives.open(cut, cut.getName(), Archives.Kind.TAR, null)) {
                e.list();
                fail("只有前 " + n + " 字节，应该报错");
            } catch (IOException expected) {
            }
            try (Archives.Engine e = Archives.open(cut, cut.getName(), Archives.Kind.TAR, null)) {
                e.extract(tmp.newFolder("cut" + n), TestFiles.GO);
                fail("只有前 " + n + " 字节，应该报错");
            } catch (IOException expected) {
            }
        }
    }

    /** 压缩包坏了才叫人重新下载；手机写不进去时这么说，会害人白下一遍。 */
    @Test
    public void onlyBrokenArchivesSayDownloadAgain() {
        assertTrue(MainActivity.describe(new java.io.EOFException()).contains("重新下载"));
        assertTrue(MainActivity.describe(new IOException("Truncated TAR archive")).contains("重新下载"));
        for (Exception e : new Exception[]{
                new java.io.FileNotFoundException("/x/a.txt: open failed: EINVAL (Invalid argument)"),
                new IOException("write failed: EIO (I/O error)"),
                new IOException("write failed: ENOSPC (No space left on device)"),
                new IOException("open failed: EACCES (Permission denied)"),
                new IOException("无法创建文件夹：x")}) {
            assertFalse(e.getMessage(), MainActivity.describe(e).contains("重新下载"));
        }
    }

    /** 可以点的路径：从「内部存储」一层一层到当前文件夹；不在里面就只有自己。 */
    @Test
    public void crumbsGoFromTheTopToHere() {
        java.io.File top = new java.io.File("/storage/emulated/0");
        java.io.File here = new java.io.File(top, "Download/启封/照片 (2)");
        assertEquals(java.util.Arrays.asList(top, new java.io.File(top, "Download"), new java.io.File(top, "Download/启封"), here),
                FileOps.crumbs(here, top));
        assertEquals(java.util.Collections.singletonList(top), FileOps.crumbs(top, top));
        // 名字只是开头一样，不算在里面
        java.io.File other = new java.io.File("/storage/emulated/01/a");
        assertEquals(java.util.Collections.singletonList(other), FileOps.crumbs(other, top));
    }
}

package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 整理空间：大文件、重复文件。 */
public class StorageTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private File root;
    static final byte[] BIG = TestFiles.random(3_000_000, 1), MID = TestFiles.random(200_000, 2), SMALL = TestFiles.random(20_000, 3);

    @Before
    public void phone() throws Exception {
        root = tmp.newFolder("phone");
        TestFiles.write(new File(root, "DCIM/a.jpg"), BIG);
        TestFiles.write(new File(root, "Download/a(1).jpg"), BIG);
        TestFiles.write(new File(root, "Pictures/WeiXin/b.jpg"), MID);
        TestFiles.write(new File(root, "Download/b copy.jpg"), MID);
        TestFiles.write(new File(root, "Documents/c.txt"), SMALL);
        TestFiles.write(new File(root, "Documents/sub/c2.txt"), SMALL);
        byte[] ends = TestFiles.random(500_000, 4), mid = ends.clone();
        mid[250_000] ^= 1;                                               // 头尾一样、中间不同
        TestFiles.write(new File(root, "Movies/x.bin"), ends);
        TestFiles.write(new File(root, "Movies/y.bin"), mid);
        TestFiles.write(new File(root, "tiny1.txt"), TestFiles.random(100, 5));
        TestFiles.write(new File(root, "tiny2.txt"), TestFiles.random(100, 5));   // 太小，不比
        TestFiles.write(new File(root, ".hidden/big.bin"), TestFiles.random(9_000_000, 6));
        TestFiles.write(new File(root, "Download/启封/.最近删除/old.jpg"), BIG);
        TestFiles.write(new File(root, "Android/data/com.x/huge.bin"), TestFiles.random(8_000_000, 7));
        TestFiles.write(new File(root, "Android/media/com.y/m.bin"), TestFiles.random(4_000_000, 8));
        new File(root, "DCIM/a.jpg").setLastModified(1_000_000_000_000L);
        new File(root, "Download/a(1).jpg").setLastModified(1_600_000_000_000L);
    }

    @Test
    public void largest() {
        List<Storage.F> top = Storage.largest(root, 3, () -> false);
        List<String> names = new ArrayList<>();
        for (Storage.F x : top) names.add(x.f.getName());
        assertEquals("Android/media 算进来，最大的是 m.bin", "m.bin", names.get(0));
        assertFalse("隐藏文件夹不算", names.contains("big.bin"));
        assertFalse("Android/data 不算", names.contains("huge.bin"));
        assertEquals(3, top.size());
        assertEquals(3_000_000, top.get(1).size);
    }

    @Test
    public void duplicates() {
        List<List<Storage.F>> d = Storage.duplicates(root, 16 * 1024, () -> false, (p, x, y) -> {});
        assertEquals("3 组重复", 3, d.size());
        assertEquals("最大的一组排第一，最早的放第一位（保留它）", "a.jpg", d.get(0).get(0).f.getName());
        for (List<Storage.F> g : d) for (Storage.F x : g) {
            assertFalse("头尾一样但中间不同的不算重复", x.f.getName().endsWith(".bin"));
            assertFalse("最近删除里的不算", x.f.getPath().contains(".最近删除"));
        }
        assertEquals(3_000_000 + 200_000 + 20_000, Storage.wastedAll(d));
    }

    @Test
    public void cancelReturnsNull() {
        assertNull(Storage.duplicates(root, 16 * 1024, () -> true, (p, x, y) -> {}));
    }
}

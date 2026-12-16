package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.Test;

/** 结霜图案：每次一样、霜只在四角、数量不会多到拖慢手机。 */
public class FrostTest {

    @Test
    public void sameEveryTime() {
        Frost a = Frost.make(984, 510, 3f, 7), b = Frost.make(984, 510, 3f, 7);
        assertEquals(a.segs.size(), b.segs.size());
        assertEquals(a.dots.size(), b.dots.size());
        assertEquals(a.dots.get(10).x, b.dots.get(10).x, 0f);
    }

    @Test
    public void onlyNearTheCorners() {
        int w = 984, h = 510;
        Frost f = Frost.make(w, h, 3f, 7);
        for (Frost.Dot d : f.dots) {
            assertFalse("卡片正中间（图标和文字那里）不能有霜点",
                    Math.abs(d.x - w / 2f) < w * 0.15f && Math.abs(d.y - h / 2f) < h * 0.2f);
            assertTrue(d.a > 0 && d.a <= 255);
        }
        for (Frost.Seg s : f.segs) assertTrue(s.a > 0 && s.a <= 255);
    }

    @Test
    public void notTooMuchWork() {
        Frost f = Frost.make(1440, 800, 4f, 7);
        assertTrue("线条数量要有上限：" + f.segs.size(), f.segs.size() < 5000);
        assertTrue(f.dots.size() < 3000);
        assertTrue("尺寸为 0 时什么都不画", Frost.make(0, 100, 3f, 7).segs.isEmpty());
    }
}

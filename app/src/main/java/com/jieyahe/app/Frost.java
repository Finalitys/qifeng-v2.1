package com.jieyahe.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 「结霜」图案：卡片四角长出的冰花（像窗户玻璃上的霜）+ 细小的霜点 + 一点白雾。
 * 只算形状，不画；同样的大小和种子，每次算出来都一样（不会闪）。
 * 不依赖安卓，可以在电脑上画预览、做测试。
 */
final class Frost {

    static final class Seg {
        final float x1, y1, x2, y2, w;
        final int a;   // 透明度 0~255

        Seg(float x1, float y1, float x2, float y2, float w, int a) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.w = w;
            this.a = a;
        }
    }

    static final class Dot {
        final float x, y, r;
        final int a;

        Dot(float x, float y, float r, int a) {
            this.x = x;
            this.y = y;
            this.r = r;
            this.a = a;
        }
    }

    /** 角上的白雾：圆心、半径、中心透明度。 */
    static final class Haze {
        final float x, y, r;
        final int a;

        Haze(float x, float y, float r, int a) {
            this.x = x;
            this.y = y;
            this.r = r;
            this.a = a;
        }
    }

    final List<Seg> segs = new ArrayList<>();
    final List<Dot> dots = new ArrayList<>();
    final List<Haze> hazes = new ArrayList<>();

    private final Random rnd;
    private final float dp;
    private float cx, cy, reach;   // 当前在画的角

    private Frost(long seed, float dp) {
        this.rnd = new Random(seed);
        this.dp = dp;
    }

    /**
     * w、h：卡片大小（像素）；dp：屏幕密度。
     * 左下、右上两个角霜多，另外两个角少一点，看起来更自然。
     */
    static Frost make(int w, int h, float dp, long seed) {
        Frost f = new Frost(seed, dp);
        if (w <= 0 || h <= 0) return f;
        float base = Math.min(Math.min(w, h) * 0.5f, 96 * dp);
        f.corner(0, h, 1f, base, w, h);      // 左下
        f.corner(w, 0, 0.9f, base, w, h);    // 右上
        f.corner(0, 0, 0.45f, base, w, h);   // 左上
        f.corner(w, h, 0.4f, base, w, h);    // 右下
        return f;
    }

    private void corner(float x, float y, float strength, float base, int w, int h) {
        cx = x;
        cy = y;
        reach = base * (0.75f + 0.25f * strength);
        float inX = x == 0 ? 1 : -1, inY = y == 0 ? 1 : -1;      // 朝卡片里面的方向
        hazes.add(new Haze(x, y, reach * 0.85f, Math.round(34 * strength)));

        // 细细的冰针：从边上往里放射，像玻璃边缘结的一圈霜
        int needles = Math.round(150 * strength);
        double inward = Math.atan2(inY, inX);
        for (int i = 0; i < needles; i++) {
            float r = reach * 0.9f * (float) Math.pow(rnd.nextFloat(), 2.2);
            double ang = rnd.nextDouble() * Math.PI / 2;
            float px = x + inX * (float) (Math.cos(ang) * r), py = y + inY * (float) (Math.sin(ang) * r);
            double d = inward + (rnd.nextFloat() - 0.5f) * 1.6f;
            float l = dp * (2.5f + 9f * rnd.nextFloat() * rnd.nextFloat());
            int a = alphaAt(px, py, 120 * (0.4f + 0.6f * rnd.nextFloat()));
            if (a >= 6) segs.add(new Seg(px, py, px + (float) Math.cos(d) * l, py + (float) Math.sin(d) * l, 0.45f * dp, a));
        }

        // 霜点：越靠近角越密
        int n = Math.round(520 * strength);
        for (int i = 0; i < n; i++) {
            float r = reach * (float) Math.pow(rnd.nextFloat(), 1.7);
            double ang = rnd.nextDouble() * Math.PI / 2;
            float px = x + inX * (float) (Math.cos(ang) * r), py = y + inY * (float) (Math.sin(ang) * r);
            int a = alphaAt(px, py, 210 * (0.3f + 0.7f * rnd.nextFloat()));
            if (a < 6) continue;
            dots.add(new Dot(px, py, dp * (0.25f + 0.6f * rnd.nextFloat() * rnd.nextFloat()), a));
        }

        // 冰花：从两条边和角上长出来，朝里面伸
        int seeds = Math.max(2, Math.round(7 * strength));
        for (int i = 0; i < seeds; i++) {
            float t = reach * 0.7f * (float) Math.pow(rnd.nextFloat(), 1.5);
            float sx, sy;
            double dir;
            int pick = rnd.nextInt(5);
            if (pick < 2) {            // 竖边上
                sx = x;
                sy = y + inY * t;
                dir = Math.atan2(rnd.nextFloat() * 0.8f - 0.4f, inX);
            } else if (pick < 4) {     // 横边上
                sx = x + inX * t;
                sy = y;
                dir = Math.atan2(inY, rnd.nextFloat() * 0.8f - 0.4f);
            } else {                   // 角上，斜着长
                sx = x;
                sy = y;
                dir = Math.atan2(inY, inX) + (rnd.nextFloat() - 0.5f) * 0.9f;
            }
            float len = reach * (0.18f + 0.3f * rnd.nextFloat()) * (0.6f + 0.4f * strength);
            grow(sx, sy, dir, len, 2, 0.75f * dp);
        }
    }

    /** 一根冰枝：主干分几节、每节微微拐弯，两边按 60° 长出小枝（冰晶是六角形的）。 */
    private void grow(float x, float y, double dir, float len, int depth, float width) {
        int steps = 2 + rnd.nextInt(3);
        float step = len / steps;
        for (int i = 0; i < steps; i++) {
            dir += (rnd.nextFloat() - 0.5f) * 0.22f;
            float nx = x + (float) Math.cos(dir) * step, ny = y + (float) Math.sin(dir) * step;
            int a = alphaAt((x + nx) / 2, (y + ny) / 2, 150);
            if (a >= 6) segs.add(new Seg(x, y, nx, ny, width * (1f - 0.12f * i), a));
            if (depth > 0) {
                float sub = len * (0.28f + 0.16f * rnd.nextFloat()) * (1f - (float) i / steps * 0.6f);
                if (rnd.nextFloat() < 0.6f) grow(nx, ny, dir + Math.PI / 3 + (rnd.nextFloat() - 0.5f) * 0.2f, sub, depth - 1, width * 0.7f);
                if (rnd.nextFloat() < 0.6f) grow(nx, ny, dir - Math.PI / 3 + (rnd.nextFloat() - 0.5f) * 0.2f, sub, depth - 1, width * 0.7f);
            }
            x = nx;
            y = ny;
        }
    }

    /** 离角越远越淡，超出范围就看不见。 */
    private int alphaAt(float px, float py, float max) {
        float d = (float) Math.hypot(px - cx, py - cy) / reach;
        if (d >= 1) return 0;
        float k = (float) Math.pow(1 - d, 1.8);
        return Math.round(max * k);
    }
}

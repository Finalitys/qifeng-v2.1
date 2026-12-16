package com.jieyahe.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 在一张卡片背景上盖一层「结霜」：四角的冰花、霜点和白雾（图案见 Frost）。
 * 大小变了才重新画一次，存成图片，之后每帧只是贴图，和普通背景一样省电。
 */
final class FrostDrawable extends Drawable {

    private final Drawable inner;
    private final float radius, dp;
    private final int rgb;               // 霜的颜色（不含透明度）
    private Bitmap frost;

    FrostDrawable(Drawable inner, float radiusPx, float dp, boolean dark) {
        this.inner = inner;
        this.radius = radiusPx;
        this.dp = dp;
        this.rgb = dark ? 0xFFFFFF : 0x7E9CB4;   // 深色底用白霜，浅色底用淡淡的冰蓝
    }

    @Override
    protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        inner.setBounds(b);
        if (frost != null) {
            frost.recycle();
            frost = null;
        }
        if (b.width() <= 0 || b.height() <= 0) return;
        try {
            frost = render(b.width(), b.height());
        } catch (OutOfMemoryError e) {
            frost = null;   // 内存不够就不画霜，卡片照常显示
        }
    }

    private Bitmap render(int w, int h) {
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Path clip = new Path();
        clip.addRoundRect(0, 0, w, h, radius, radius, Path.Direction.CW);
        c.clipPath(clip);
        Frost f = Frost.make(w, h, dp, 7);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (Frost.Haze z : f.hazes) {
            p.setShader(new RadialGradient(z.x, z.y, z.r, (z.a << 24) | rgb, rgb, Shader.TileMode.CLAMP));
            c.drawCircle(z.x, z.y, z.r, p);
        }
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (Frost.Seg s : f.segs) {
            p.setColor((s.a << 24) | rgb);
            p.setStrokeWidth(s.w);
            c.drawLine(s.x1, s.y1, s.x2, s.y2, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (Frost.Dot d : f.dots) {
            p.setColor((d.a << 24) | rgb);
            c.drawCircle(d.x, d.y, d.r, p);
        }
        return bm;
    }

    @Override
    public void draw(Canvas c) {
        inner.draw(c);
        if (frost != null && !frost.isRecycled()) {
            Rect b = getBounds();
            c.drawBitmap(frost, b.left, b.top, null);
        }
    }

    @Override
    public void getOutline(Outline o) {
        inner.getOutline(o);
    }

    @Override
    public void setAlpha(int a) {
        inner.setAlpha(a);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        inner.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}

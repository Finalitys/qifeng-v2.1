package com.jieyahe.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 苹果风格的"玻璃"：半透明渐变底 + 上半部分的柔和反光 + 上亮下暗的高光描边。
 * 全是静态渐变，没有实时模糊，和普通背景一样省电。
 */
final class GlassDrawable extends Drawable {

    private final float radius, strokeW;
    private final int top, bottom;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int alpha = 255;

    /** top/bottom：底色从上到下的渐变（带透明度）。 */
    GlassDrawable(float radiusPx, float strokePx, int top, int bottom) {
        this.radius = radiusPx;
        this.strokeW = strokePx;
        this.top = top;
        this.bottom = bottom;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(strokePx);
    }

    @Override
    protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        float h = Math.max(1, b.height());
        fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, b.top, 0, b.top + h * 0.5f, 0x17FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        rim.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                MainActivity.DARK ? new int[]{0x66FFFFFF, 0x1AFFFFFF, 0x0FFFFFFF, 0x24FFFFFF}
                        : new int[]{0x0F000000, 0x0F000000, 0x14000000, 0x1F000000},   // 浅色：淡淡的灰边
                new float[]{0f, 0.35f, 0.8f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float s = strokeW / 2f;
        r.set(b.left + s, b.top + s, b.right - s, b.bottom - s);
        float rr = Math.max(0, radius - s);
        fill.setAlpha(alpha);
        sheen.setAlpha(alpha);
        rim.setAlpha(alpha);
        c.drawRoundRect(r, rr, rr, fill);
        c.drawRoundRect(r, rr, rr, sheen);
        c.drawRoundRect(r, rr, rr, rim);
    }

    @Override
    public void getOutline(Outline o) {
        o.setRoundRect(getBounds(), radius);
    }

    @Override
    public void setAlpha(int a) {
        alpha = a;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        fill.setColorFilter(cf);
        sheen.setColorFilter(cf);
        rim.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}

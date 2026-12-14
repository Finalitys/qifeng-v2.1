package com.jieyahe.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import java.util.Locale;

/** 苹果「文件」App 风格的图标：文件夹，或者带彩色后缀标签的小文档。 */
final class FileIcon extends Drawable {

    private final boolean dir;
    private final String ext;
    private final int color;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    private FileIcon(boolean dir, String ext, int color) {
        this.dir = dir;
        this.ext = ext;
        this.color = color;
    }

    static FileIcon folder() {
        return new FileIcon(true, "", 0);
    }

    static FileIcon forName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        String e = dot >= 0 && dot < n.length() - 1 ? n.substring(dot + 1) : "";
        return new FileIcon(false, e.length() > 4 ? e.substring(0, 4) : e, colorFor(e));
    }

    static int colorFor(String e) {
        switch (e) {
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp": case "heic": case "heif":
                return 0xFF3FA79B;
            case "mp4": case "mkv": case "avi": case "mov": case "3gp": case "webm": case "flv": case "wmv":
                return 0xFF8E6FD8;
            case "mp3": case "wav": case "flac": case "aac": case "m4a": case "ogg": case "amr": case "wma":
                return 0xFFD9608F;
            case "zip": case "7z": case "rar": case "tar": case "gz": case "tgz": case "bz2": case "xz":
                return 0xFFD97757;
            case "apk":
                return 0xFF7FAE4E;
            case "pdf":
                return 0xFFD9564A;
            case "doc": case "docx": case "txt": case "md": case "rtf":
                return 0xFF4F82E0;
            case "xls": case "xlsx": case "csv":
                return 0xFF3E9E66;
            case "ppt": case "pptx":
                return 0xFFE0843C;
            default:
                return 0xFF8A877F;
        }
    }

    @Override
    public void draw(Canvas c) {
        float l = getBounds().left, t = getBounds().top;
        float s = Math.min(getBounds().width(), getBounds().height());
        if (dir) drawFolder(c, l, t, s);
        else drawDoc(c, l, t, s);
    }

    private void drawFolder(Canvas c, float l, float t, float s) {
        // 后片（带标签）
        p.setShader(null);
        p.setColor(0xFFB3593A);
        c.drawRoundRect(new RectF(l + s * 0.06f, t + s * 0.16f, l + s * 0.46f, t + s * 0.36f), s * 0.06f, s * 0.06f, p);
        c.drawRoundRect(new RectF(l + s * 0.06f, t + s * 0.22f, l + s * 0.94f, t + s * 0.80f), s * 0.08f, s * 0.08f, p);
        // 前片（渐变，有一点立体感）
        RectF front = new RectF(l + s * 0.06f, t + s * 0.30f, l + s * 0.94f, t + s * 0.84f);
        p.setShader(new LinearGradient(0, front.top, 0, front.bottom, 0xFFEE9A79, 0xFFD46E4E, Shader.TileMode.CLAMP));
        c.drawRoundRect(front, s * 0.08f, s * 0.08f, p);
        p.setShader(null);
        p.setColor(0x40FFFFFF);
        c.drawRect(front.left + s * 0.06f, front.top + s * 0.02f, front.right - s * 0.06f, front.top + s * 0.045f, p);
    }

    private void drawDoc(Canvas c, float l, float t, float s) {
        float w = s * 0.66f, h = s * 0.86f;
        float x = l + (s - w) / 2f, y = t + (s - h) / 2f;
        float fold = s * 0.2f, r = s * 0.07f;
        // 纸张（右上角折角）
        Path paper = new Path();
        paper.moveTo(x + r, y);
        paper.lineTo(x + w - fold, y);
        paper.lineTo(x + w, y + fold);
        paper.lineTo(x + w, y + h - r);
        paper.quadTo(x + w, y + h, x + w - r, y + h);
        paper.lineTo(x + r, y + h);
        paper.quadTo(x, y + h, x, y + h - r);
        paper.lineTo(x, y + r);
        paper.quadTo(x, y, x + r, y);
        paper.close();
        p.setShader(new LinearGradient(0, y, 0, y + h, 0xFFF4F2EC, 0xFFDCD8CF, Shader.TileMode.CLAMP));
        c.drawPath(paper, p);
        p.setShader(null);
        Path corner = new Path();
        corner.moveTo(x + w - fold, y);
        corner.lineTo(x + w - fold, y + fold - r * 0.6f);
        corner.quadTo(x + w - fold, y + fold, x + w - fold + r * 0.6f, y + fold);
        corner.lineTo(x + w, y + fold);
        corner.close();
        p.setColor(0xFFBDB8AD);
        c.drawPath(corner, p);
        // 后缀标签
        RectF tag = new RectF(x - s * 0.04f, y + h * 0.56f, x + w + s * 0.04f, y + h * 0.80f);
        p.setColor(color);
        c.drawRoundRect(tag, s * 0.05f, s * 0.05f, p);
        if (!ext.isEmpty()) {
            p.setColor(0xFFFFFFFF);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(s * (ext.length() > 3 ? 0.15f : 0.18f));
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(ext.toUpperCase(Locale.ROOT), tag.centerX(), tag.centerY() - (fm.ascent + fm.descent) / 2f, p);
        }
    }

    @Override
    public void setAlpha(int a) {
        p.setAlpha(a);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        p.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}

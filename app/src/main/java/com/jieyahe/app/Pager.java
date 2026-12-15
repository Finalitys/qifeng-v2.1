package com.jieyahe.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** 左右滑动切换的几页（不依赖额外库），底部有苹果风格的小圆点。 */
final class Pager extends FrameLayout {

    interface Listener {
        void onPage(int page);
    }

    private final List<View> pages = new ArrayList<>();
    private final LinearLayout dots;
    private final int slop;
    private final float density;
    private int current;
    private float drag;
    private boolean dragging;
    private float downX, downY, startX;
    private VelocityTracker vt;
    private ValueAnimator anim;
    private Listener listener;

    Pager(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        dots = new LinearLayout(c);
        dots.setGravity(Gravity.CENTER);
        LayoutParams lp = new LayoutParams(-2, (int) (24 * density), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = (int) (6 * density);
        addView(dots, lp);
    }

    void setListener(Listener l) {
        listener = l;
    }

    void addPage(View v) {
        pages.add(v);
        addView(v, pages.size() - 1, new LayoutParams(-1, -1));
        View dot = new View(getContext());
        int s = (int) (7 * density);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(s, s);
        dl.leftMargin = dl.rightMargin = (int) (4 * density);
        dots.addView(dot, dl);
        updateDots();
    }

    int current() {
        return current;
    }

    void goTo(int page, boolean animated) {
        page = Math.max(0, Math.min(pages.size() - 1, page));
        if (!animated || getWidth() == 0) {
            if (anim != null) anim.cancel();
            boolean changed = page != current;
            current = page;
            drag = 0;
            apply();
            updateDots();
            if (changed && listener != null) listener.onPage(current);
            return;
        }
        settle(page);
    }

    private void updateDots() {
        for (int i = 0; i < dots.getChildCount(); i++) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(MainActivity.ink(i == current ? 0xEE : 0x55));
            dots.getChildAt(i).setBackground(g);
        }
    }

    private void apply() {
        int w = getWidth();
        for (int i = 0; i < pages.size(); i++) {
            View v = pages.get(i);
            float tx = (i - current) * w + drag;
            v.setTranslationX(tx);
            v.setVisibility(Math.abs(tx) < w ? VISIBLE : INVISIBLE);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        apply();
    }

    private void track(MotionEvent ev) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(ev);
    }

    private boolean wantsDrag(MotionEvent ev) {
        float dx = ev.getX() - downX, dy = ev.getY() - downY;
        return Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.4f;
    }

    private void beginDrag(MotionEvent ev) {
        dragging = true;
        if (anim != null) anim.cancel();
        startX = ev.getX() - drag;
        getParent().requestDisallowInterceptTouchEvent(true);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        track(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                dragging = false;
                if (anim != null && anim.isRunning()) {   // 动画中途按住：接着拖
                    beginDrag(ev);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && wantsDrag(ev)) beginDrag(ev);
                return dragging;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) recycle();
                return dragging;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        track(ev);
        int w = Math.max(1, getWidth());
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) {
                    if (!wantsDrag(ev)) return true;
                    beginDrag(ev);
                }
                float d = ev.getX() - startX;
                boolean edge = (current == 0 && d > 0) || (current == pages.size() - 1 && d < 0);
                drag = edge ? d * 0.3f : d;                    // 到头了有阻力
                apply();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    vt.computeCurrentVelocity(1000);
                    float vx = vt.getXVelocity();
                    int target = current;
                    float fling = 600 * density;
                    if (drag < -w * 0.3f || vx < -fling) target = current + 1;
                    else if (drag > w * 0.3f || vx > fling) target = current - 1;
                    dragging = false;
                    settle(Math.max(0, Math.min(pages.size() - 1, target)));
                }
                recycle();
                return true;
        }
        return true;
    }

    private void recycle() {
        if (vt != null) {
            vt.recycle();
            vt = null;
        }
    }

    private void settle(int target) {
        int w = getWidth();
        boolean changed = target != current;
        drag = drag + (target - current) * w;   // 换算到新页面的坐标，位置不跳
        current = target;
        updateDots();
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(drag, 0f);
        anim.setDuration((long) Math.min(320, 160 + Math.abs(drag) / Math.max(1, w) * 220));
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            drag = (float) a.getAnimatedValue();
            apply();
        });
        anim.start();
        if (changed && listener != null) listener.onPage(current);
    }
}

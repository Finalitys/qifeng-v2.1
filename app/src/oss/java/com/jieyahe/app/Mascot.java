package com.jieyahe.app;

import android.content.Context;
import android.view.View;

import java.util.function.Consumer;

/** 开源版：没有吉祥物，这些位置留空。 */
final class Mascot {

    private Mascot() {}

    /** 这个版本有没有吉祥物（设置里决定显不显示开关）。 */
    static boolean available() {
        return false;
    }

    static String switchTitle() {
        return null;
    }

    static String switchSub() {
        return null;
    }

    static View home(Context c, float density, Consumer<String> say) {
        return null;
    }

    static View working(Context c, float density) {
        return null;
    }

    static void setPaused(View v, boolean paused) {
    }
}

package com.jieyahe.app;

import android.content.Context;
import android.view.View;

import java.util.function.Consumer;

/** 开源版：没有吉祥物，这些位置留空。 */
final class Mascot {

    private Mascot() {}

    static View home(Context c, float density, Consumer<String> say) {
        return null;
    }

    static View working(Context c, float density) {
        return null;
    }

    static void setPaused(View v, boolean paused) {
    }
}

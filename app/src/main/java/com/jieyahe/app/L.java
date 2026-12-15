package com.jieyahe.app;

import java.util.HashMap;
import java.util.Map;

/**
 * 界面语言。代码里直接写中文，显示时用 L.t("中文") 换成当前语言；
 * 没有翻译的就原样显示中文，所以漏翻也不会出错。不依赖安卓，桌面测试也能用。
 */
final class L {

    private L() {}

    static volatile boolean en;

    private static final Map<String, String> EN = new HashMap<>();

    static {
        En.fill(EN);
    }

    /** 某个版本自己的额外翻译（比如自用版的吉祥物台词）。 */
    static void extra(String zh, String e) {
        EN.put(zh, e);
    }

    static String t(String zh) {
        if (!en || zh == null) return zh;
        String e = EN.get(zh);
        return e == null ? zh : e;
    }

    /** 测试用：有没有这句的英文。 */
    static boolean has(String zh) {
        return EN.containsKey(zh);
    }
}

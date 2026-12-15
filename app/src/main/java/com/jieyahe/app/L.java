package com.jieyahe.app;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 界面语言。代码里直接写中文，显示时用 L.t("中文") 换成当前语言。
 * 找不到翻译时：日语、韩语先退回英文，再退回中文；繁体退回简体。所以漏翻也不会出错。
 * 不依赖安卓，桌面测试也能用。
 *
 * 加一种新语言：仿照 En.java 写一个表，在下面 CODES / NAMES / 静态块里登记。
 */
final class L {

    private L() {}

    /** 设置里能选的语言（"" = 跟随系统）。名字用各自的语言写。 */
    static final String[] CODES = {"", "zh", "zh-Hant", "en", "ja", "ko"};
    static final String[] NAMES = {"跟随系统", "简体中文", "繁體中文", "English", "日本語", "한국어"};

    private static final Map<String, Map<String, String>> TABLES = new HashMap<>();

    static {
        TABLES.put("en", new HashMap<>());
        TABLES.put("ja", new HashMap<>());
        TABLES.put("ko", new HashMap<>());
        TABLES.put("zh-Hant", new HashMap<>());
        En.fill(TABLES.get("en"));
        Ja.fill(TABLES.get("ja"));
        Ko.fill(TABLES.get("ko"));
        Hant.fill(TABLES.get("zh-Hant"));
    }

    /** 当前语言："zh"、"zh-Hant"、"en"、"ja"、"ko"。 */
    static volatile String lang = "zh";

    /** 把设置里的选择（可能是 "" 跟随系统）变成真正的语言。 */
    static void set(String choice) {
        lang = choice == null || choice.isEmpty() || !TABLES.containsKey(choice) && !"zh".equals(choice)
                ? fromSystem(Locale.getDefault()) : choice;
    }

    static String fromSystem(Locale d) {
        String l = d.getLanguage();
        if ("zh".equals(l)) {
            String r = d.getCountry();
            boolean hant = "Hant".equals(d.getScript()) || "TW".equals(r) || "HK".equals(r) || "MO".equals(r);
            return hant ? "zh-Hant" : "zh";
        }
        if ("ja".equals(l) || "ko".equals(l)) return l;
        return "en";
    }

    static String t(String zh) {
        String g = lang;
        if (zh == null || "zh".equals(g)) return zh;
        Map<String, String> m = TABLES.get(g);
        String s = m == null ? null : m.get(zh);
        if (s == null && !"zh-Hant".equals(g)) s = TABLES.get("en").get(zh);
        return s == null ? zh : s;
    }

    /** 带占位符的句子，比如 L.f("删除%s？", 名字)：不同语言词序不一样时用它。 */
    static String f(String zhFormat, Object... args) {
        return String.format(Locale.ROOT, t(zhFormat), args);
    }

    /** 日期格式用的地区。 */
    static Locale locale() {
        switch (lang) {
            case "en": return Locale.US;
            case "ja": return Locale.JAPAN;
            case "ko": return Locale.KOREA;
            case "zh-Hant": return Locale.TAIWAN;
            default: return Locale.CHINA;
        }
    }

    /** 某个版本自己的额外翻译（比如自用版的吉祥物台词）。null 表示这种语言不翻。 */
    static void extra(String zh, String en, String ja, String ko, String hant) {
        if (en != null) TABLES.get("en").put(zh, en);
        if (ja != null) TABLES.get("ja").put(zh, ja);
        if (ko != null) TABLES.get("ko").put(zh, ko);
        if (hant != null) TABLES.get("zh-Hant").put(zh, hant);
    }

    /** 测试用：某种语言有没有这句。 */
    static boolean has(String code, String zh) {
        Map<String, String> m = TABLES.get(code);
        return m != null && m.containsKey(zh);
    }
}

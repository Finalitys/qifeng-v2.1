package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 代码里每一句要显示的话，在英文、日文、韩文、繁体里都有翻译。 */
public class TranslationTest {

    @After
    public void reset() {
        L.set("zh");
    }

    static File sourceDir() {
        for (String p : new String[]{"src/main/java/com/jieyahe/app", "app/src/main/java/com/jieyahe/app"}) {
            File f = new File(p);
            if (f.isDirectory()) return f;
        }
        throw new IllegalStateException("找不到源代码文件夹");
    }

    static Set<String> usedStrings() throws Exception {
        Set<String> used = new TreeSet<>();
        Pattern p = Pattern.compile("L\\.[tf]\\(\"((?:[^\"\\\\]|\\\\.)*)\"");
        File[] fs = sourceDir().listFiles((d, n) -> n.endsWith(".java") && !n.equals("L.java"));
        assertNotNull(fs);
        for (File f : fs) {
            Matcher m = p.matcher(new String(Files.readAllBytes(f.toPath()), "UTF-8"));
            while (m.find()) used.add(m.group(1).replace("\\n", "\n").replace("\\\"", "\""));
        }
        Pattern han = Pattern.compile(".*[\\u4e00-\\u9fff].*", Pattern.DOTALL);
        for (Social.App a : Social.App.values()) if (han.matcher(a.label).matches()) used.add(a.label);
        for (Social.Cat c : Social.Cat.values()) used.add(c.label);
        used.remove("Download/启封");      // 文件夹名，不翻译
        return used;
    }

    @Test
    public void everyStringIsTranslated() throws Exception {
        Set<String> used = usedStrings();
        assertTrue("应该找到几百句", used.size() > 300);
        for (String code : new String[]{"en", "ja", "ko", "zh-Hant"}) {
            List<String> miss = new ArrayList<>();
            for (String u : used) if (!L.has(code, u)) miss.add(u);
            assertTrue(code + " 缺翻译：" + miss, miss.isEmpty());
        }
    }

    @Test
    public void placeholdersMatch() throws Exception {
        Pattern ph = Pattern.compile("%[sd]");
        for (String code : new String[]{"en", "ja", "ko", "zh-Hant"}) {
            L.set(code);
            for (String u : usedStrings()) {
                if (!u.contains("%")) continue;
                assertEquals(code + " 的占位符个数要一样：" + u, count(ph, u), count(ph, L.t(u)));
            }
        }
    }

    private static int count(Pattern p, String s) {
        Matcher m = p.matcher(s);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    @Test
    public void systemLanguage() {
        assertEquals("zh-Hant", L.fromSystem(new java.util.Locale("zh", "TW")));
        assertEquals("zh", L.fromSystem(new java.util.Locale("zh", "CN")));
        assertEquals("ja", L.fromSystem(java.util.Locale.JAPAN));
        assertEquals("ko", L.fromSystem(java.util.Locale.KOREA));
        assertEquals("en", L.fromSystem(java.util.Locale.GERMANY));
    }
}

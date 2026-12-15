package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

/** 闪退记录：只记代码位置，不记文件名等个人信息；最多 3 条，30 天自动删。 */
public class CrashLogTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static Throwable boom() {
        try {
            throw new IllegalStateException("打不开 /storage/emulated/0/Download/我的私人照片.zip",
                    new java.io.IOException("secret-token-123 /sdcard/DCIM/IMG_0001.jpg"));
        } catch (IllegalStateException e) {
            return e;
        }
    }

    @Test
    public void keepsOnlyCodeLocations() {
        String s = CrashLog.format(boom(), "2.8", 34, 1_700_000_000_000L);
        assertTrue(s.contains("Qifeng 2.8 · Android API 34"));
        assertTrue("记异常类型", s.contains("java.lang.IllegalStateException"));
        assertTrue("记原因的类型", s.contains("Caused by: java.io.IOException"));
        assertTrue("记代码位置", s.contains("CrashLogTest.boom(CrashLogTest.java:"));
        for (String leak : new String[]{"私人照片", "storage", "sdcard", "IMG_0001", "secret-token", "Download"}) {
            assertFalse("不能记下：" + leak, s.contains(leak));
        }
    }

    @Test
    public void limitsSize() {
        Throwable a = new RuntimeException("a"), b = new RuntimeException("b", a);
        a.initCause(b);                                           // 互相是原因，不能死循环
        String s = CrashLog.format(b, "1", 30, 0);
        assertTrue(s.split("Caused by").length <= CrashLog.MAX_CAUSES);
        StackTraceElement[] deep = new StackTraceElement[500];
        for (int i = 0; i < deep.length; i++) deep[i] = new StackTraceElement("C", "m", "C.java", i);
        RuntimeException d = new RuntimeException();
        d.setStackTrace(deep);
        String t = CrashLog.format(d, "1", 30, 0);
        assertTrue(t.contains("… " + (500 - CrashLog.MAX_FRAMES) + " more"));
        assertTrue("一条记录很小", t.length() < 2000);
    }

    @Test
    public void keepsThreeForThirtyDays() throws Exception {
        File dir = new File(tmp.getRoot(), "crash");
        long day = 24L * 3600 * 1000, now = 100 * day;
        CrashLog.save(dir, "old", now - 40 * day);
        CrashLog.prune(dir, now);
        assertEquals("超过 30 天的删掉", 0, CrashLog.list(dir).size());
        for (int i = 1; i <= 5; i++) CrashLog.save(dir, "c" + i, now + i);
        assertEquals("只留 3 条", 3, CrashLog.list(dir).size());
        assertEquals(now + 5, CrashLog.newest(dir));
        assertTrue(CrashLog.readAll(dir).startsWith("c5"));
        assertFalse(CrashLog.readAll(dir).contains("c2"));
        CrashLog.clear(dir);
        assertEquals("", CrashLog.readAll(dir));
        assertEquals(0, CrashLog.newest(dir));
    }
}

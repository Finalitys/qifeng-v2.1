package com.jieyahe.app;

import static org.junit.Assert.*;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** 社交文件、网盘下载：认 App、不重复算、跳过隐藏的、自己添加的文件夹。 */
public class SocialTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private File r;

    @Before
    public void phone() throws Exception {
        r = tmp.newFolder("phone");
        for (String p : new String[]{
                "Download/WeiXin/doc.pdf",
                "Download/Telegram/movie.zip",
                "Telegram/Telegram Documents/a.7z",
                "Pictures/Twitter/pic.jpg",
                "Pictures/X/pic2.jpg",
                "Xbox/save.dat",                                                  // 不该算成 X
                "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents/w.rar",
                "Android/media/com.whatsapp/WhatsApp/Media/.Statuses/s.jpg",       // 隐藏的不要
                "BaiduNetdisk/big.zip",
                "Quark/Download/q.rar",
                "Quark/Download/sub/q2.zip",
                "Download/阿里云盘/ali.7z",
                "Download/115/x.zip",
                "Download/Thunder/t.iso",
                "Download/telegram-notes.txt",                                     // 是文件，不是文件夹
                "MyStuff/Cloud/c1.zip",
                "MyStuff/Cloud/deep/c2.pdf",
        }) TestFiles.write(r, p);
        new File(r, "Download/OneDrive").mkdirs();                                 // 空文件夹也算「有」
        Social.custom.clear();
    }

    @After
    public void reset() {
        Social.custom.clear();
    }

    private Set<String> names(Social.Result res) {
        Set<String> s = new TreeSet<>();
        for (Social.Found f : res.files) s.add(f.name);
        return s;
    }

    @Test
    public void findsApps() {
        assertEquals(Arrays.asList(Social.App.WECHAT, Social.App.TELEGRAM, Social.App.X, Social.App.WHATSAPP),
                Social.present(r, Social.Group.SOCIAL));
        assertEquals(Arrays.asList(Social.App.BAIDU, Social.App.ALIYUN, Social.App.QUARK, Social.App.P115, Social.App.XUNLEI, Social.App.ONEDRIVE),
                Social.present(r, Social.Group.CLOUD));
    }

    @Test
    public void scansFiles() {
        assertEquals(new TreeSet<>(Arrays.asList("movie.zip", "a.7z")), names(Social.scan(r, Social.App.TELEGRAM, () -> false)));
        assertEquals("Quark 和 Quark/Download 重叠时不重复算", 2, Social.scan(r, Social.App.QUARK, () -> false).files.size());
        Social.Result wa = Social.scan(r, Social.App.WHATSAPP, () -> false);
        assertEquals("跳过隐藏的 .Statuses", new TreeSet<>(Arrays.asList("w.rar")), names(wa));
        assertEquals(Social.Cat.ARCHIVE, wa.files.get(0).cat);
        assertEquals(2, Social.scan(r, Social.App.X, () -> false).files.size());
        Social.Result wc = Social.scan(r, Social.App.WECHAT, () -> false);
        assertEquals(1, wc.files.size());
        assertTrue(wc.scanned.contains("微信下载"));
    }

    @Test
    public void customFolders() {
        assertFalse("没添加时不显示「我添加的」", Social.present(r, Social.Group.CLOUD).contains(Social.App.MINE_CLOUD));
        String rel = Social.relative(r, new File(r, "MyStuff/Cloud"));
        assertEquals("MyStuff/Cloud", rel);
        Social.custom.put(Social.Group.CLOUD, new ArrayList<>(Arrays.asList(rel)));
        List<Social.App> cloud = Social.present(r, Social.Group.CLOUD);
        assertEquals("「我添加的」排在最后", Social.App.MINE_CLOUD, cloud.get(cloud.size() - 1));
        assertFalse("网盘里加的不出现在社交里", Social.present(r, Social.Group.SOCIAL).contains(Social.App.MINE_SOCIAL));
        Social.Result res = Social.scan(r, Social.App.MINE_CLOUD, () -> false);
        assertEquals(new TreeSet<>(Arrays.asList("c1.zip", "c2.pdf")), names(res));
        assertEquals(Arrays.asList("Cloud"), res.scanned);
        assertFalse("「能认出的 App」列表里没有「我添加的」", Social.names(Social.Group.CLOUD).contains("我添加的"));
    }

    @Test
    public void relativePaths() throws Exception {
        assertEquals("", Social.relative(r, r));
        assertNull("手机存储外面的不行", Social.relative(r, tmp.newFolder("elsewhere")));
        assertNull("../ 绕出去也不行", Social.relative(r, new File(r, "../elsewhere2")));
    }
}

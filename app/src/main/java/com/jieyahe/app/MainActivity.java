package com.jieyahe.app;

import android.annotation.SuppressLint;
import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Insets;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.ExifInterface;
import android.media.MediaScannerConnection;
import android.media.ThumbnailUtils;
import android.util.LruCache;
import android.util.Size;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class MainActivity extends Activity {

    // 配色：深色（默认）和浅色两套，打开 App 时按设置选一套
    static boolean DARK = true;
    static int BG, SHEET, MENU, LINE, ACCENT, INK, MUTED, RED;
    static final int ON_ACCENT = 0xFFFFFFFF;

    static {
        palette(true);
    }

    static void palette(boolean dark) {
        DARK = dark;
        if (dark) {
            BG = 0xFF1F1E1D;        // 深色底
            SHEET = 0xFF2A2927;     // 弹出卡片
            MENU = 0xF52C2B29;      // 菜单（略透）
            LINE = 0x14FFFFFF;      // 分割线
            ACCENT = 0xFFD97757;    // 陶土橙
            INK = 0xFFF0EEE6;       // 主文字
            MUTED = 0xFF9C988E;     // 次要文字
            RED = 0xFFFF6B5E;       // 删除
        } else {
            BG = 0xFFF4F3EE;        // 暖白底
            SHEET = 0xFFFFFFFF;
            MENU = fg(0xF7);
            LINE = 0x1A000000;
            ACCENT = 0xFFC96442;    // 陶土橙（深一点，白底上看得清）
            INK = 0xFF1F1E1D;
            MUTED = 0xFF73706A;
            RED = 0xFFE0443A;
        }
    }

    /** 叠在底色上的一层：深色模式是白色，浅色模式是黑色。a = 透明度。 */
    static int fg(int a) {
        return (a << 24) | (DARK ? 0xFFFFFF : 0x000000);
    }

    /** 主文字颜色，带透明度。 */
    static int ink(int a) {
        return (a << 24) | (INK & 0xFFFFFF);
    }

    static final int REQ_PICK = 1;
    static final int REQ_PERM = 2;
    static final int REQ_IMPORT = 3;
    static final int REQ_NOTIFY = 5;
    static final int REQ_CAMERA = 4;

    static final String[] SORTS = {"默认", "名称", "日期", "类型", "大小"};

    enum Screen {HOME, ARCHIVE, TRASH, SOCIAL, SETTINGS, BIG, DUP}

    private final ExecutorService exec = workers(1);
    private final ExecutorService listExec = workers(1);    // 读文件夹，不卡界面
    private final ExecutorService scanExec = workers(1);    // 大文件、重复文件：可能要扫很久，单独一个
    private final ExecutorService thumbExec = workers(2);   // 做缩略图

    /** 后台干活的线程。启封被划掉后线程已经停了，这时再派活就当没说；默认的做法是抛异常，会闪退。 */
    static ExecutorService workers(int n) {
        return new ThreadPoolExecutor(n, n, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), new ThreadPoolExecutor.DiscardPolicy());
    }

    static final Archives.Progress NOOP = new Archives.Progress() {
        @Override
        public boolean cancelled() {
            return false;
        }

        @Override
        public void onFile(String name) {
        }

        @Override
        public void onBytes(long n) {
        }
    };
    private final Handler ui = new Handler(Looper.getMainLooper());
    private float dp;

    private FrameLayout root;
    private FrameLayout content;
    private Screen screen = Screen.HOME;

    // 三页：文件管理 | 首页 | 位置
    private Pager pager;
    private FrameLayout pageFiles, pageHome, pagePlaces;
    private View homeKe;   // 首页吉祥物（开源版没有，是 null）

    // 当前打开的压缩包
    private File archFile;
    private String archName;
    private boolean archTemp;
    private Unfinished unfinished;     // 记着正在解到哪，被强行关掉后好清理
    private static boolean askedUnfinished;      // 每次启动只问一次
    private boolean archOutside;       // 是别的 App（微信、文件管理……）用「打开方式」送来的
    private Archives.Kind archKind;
    private char[] password;
    private List<Archives.Item> items;
    private long totalBytes;

    // 文件管理
    private File fmRoot, fmDir;
    private File fmMark;            // 从别的列表跳过来找的那个文件：滑到它那里，底色标出来
    private boolean fmReveal;       // 还没滑过去
    private Screen fmReturn;        // 从哪个列表跳过来的，返回时回到那里
    private File fmReturnDir;
    private String fmRootName;
    private int sortMode;
    private boolean searching, selecting;
    private String query = "";
    private final Set<File> selected = new LinkedHashSet<>();
    private final List<File> clip = new ArrayList<>();
    private boolean clipCut;
    private File cameraFile;
    private final List<Entry> fmAll = new ArrayList<>();
    private final List<Entry> fmShown = new ArrayList<>();
    private BaseAdapter fmAdapter;
    private ListView fmList;
    private File fmListDir;
    private TextView fmTitle;
    private int fmGen;
    private final Map<String, List<Entry>> fmCache = new LinkedHashMap<String, List<Entry>>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<MainActivity.Entry>> e) {
            return size() > 8;     // 记住最近 8 个文件夹，返回上一级时立刻显示
        }
    };
    private final Map<String, Long> fmCacheSig = new HashMap<>();
    private final Map<String, int[]> fmScroll = new HashMap<>();

    // 缩略图
    private final LruCache<String, Bitmap> thumbs = new LruCache<String, Bitmap>(
            (int) Math.min(32 * 1024, Runtime.getRuntime().maxMemory() / 1024 / 12)) {
        @Override
        protected int sizeOf(String k, Bitmap b) {
            return Math.max(1, b.getByteCount() / 1024);
        }
    };
    private final Set<String> thumbPending = new HashSet<>();
    private final Set<String> thumbFailed = new HashSet<>();
    private final Map<String, Boolean> thumbWanted = new ConcurrentHashMap<>();

    private Trash trash;

    // 设置
    private android.content.SharedPreferences prefs;
    static final String GITHUB = "https://github.com/Finalitys/qifeng-v2.1";

    // 压缩包里：只解压选中的文件
    private boolean archPicking;
    private final Set<String> archPicked = new LinkedHashSet<>();
    private Runnable archPickUi;

    // 社交文件、大文件：多选
    private boolean picking;
    private final Set<File> picked = new LinkedHashSet<>();
    private List<Entry> pickEntries;
    private ListView pickLv;
    private Runnable pickUi;
    private int[] keepScroll;

    // 大文件、重复文件
    static final int BIG_N = 100;
    static final long DUP_MIN = 16 * 1024;
    private List<Storage.F> bigData;
    private boolean bigFresh;
    private volatile int bigGen;
    private List<List<Storage.F>> dupData;
    private boolean dupFresh;
    private ListView dupLv;         // 重复文件的列表，回来时停在原来的位置
    private volatile int dupGen;
    private String dupStatus = "";
    private TextView waitText;

    // 桌面长按图标的快捷方式
    static final String ACTION_GO = "com.jieyahe.app.GO";

    static final Set<String> IMG_EXT = new HashSet<>(java.util.Arrays.asList(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif"));
    static final Set<String> TXT_EXT = new HashSet<>(java.util.Arrays.asList(
            "txt", "md", "log", "json", "xml", "csv", "ini", "cfg", "conf", "yml", "yaml", "html", "htm", "css", "js",
            "java", "py", "c", "h", "cpp", "kt", "sh", "bat", "srt", "ass", "lrc", "properties", "toml", "sql", "nfo"));

    // 社交文件（微信 / QQ）
    private Screen archiveFrom = Screen.HOME;          // 从哪个页面打开的压缩包，返回时回到那里
    private Social.App socialApp = Social.App.WECHAT;
    private Social.Group socialGroup = Social.Group.SOCIAL;
    private List<Social.App> socialApps;          // 这台手机上找得到文件夹的 App（进来时算一次）
    private Social.Cat socialCat = Social.Cat.ALL;
    private int socialSort;                            // 0 最新 1 最大 2 名称
    private final Map<Social.App, Social.Result> socialData = new HashMap<>();
    private final Set<Social.App> socialFresh = new HashSet<>();   // 这次进来已经重新扫过的
    private volatile int socialGen;
    static final String[] SOCIAL_SORTS = {"最新", "最大", "名称"};
    private LinearLayout fmSegments, fmBar;

    // 弹出菜单（盖在整个窗口上）
    private FrameLayout menuLayer;

    // 进度遮罩
    private FrameLayout overlay;
    private TextView ovTitle, ovDetail, ovPercent, ovCancel;
    private boolean resumed;           // 现在看不看得见启封
    private boolean keptAlive;         // 这次的活已经请系统「先别关」了
    private long notifiedAt;           // 通知栏进度上次更新的时间
    private final Runnable keepAliveLater = this::keepAlive;
    private final Runnable askNotifyLater = this::askNotify;
    private ProgressBar ovBar;
    private String ovVerb = L.t("已解出");
    private boolean busy;
    private volatile boolean cancel;
    private volatile long opTotal;

    private Runnable pendingAfterPermission;

    // ================= 生命周期 =================

    @Override
    protected void onCreate(Bundle state) {
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        palette(wantDark());
        setTheme(DARK ? R.style.AppTheme : R.style.AppTheme_Light);
        super.onCreate(state);
        installCrashLog();
        applyLang();
        dp = getResources().getDisplayMetrics().density;
        root = new FrameLayout(this);
        root.setBackground(backdrop());
        content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        setupSystemBars();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
        pager = new Pager(this);
        pageFiles = new FrameLayout(this);
        pageHome = new FrameLayout(this);
        pagePlaces = new FrameLayout(this);
        pager.addPage(pageFiles);
        pager.addPage(pageHome);
        pager.addPage(pagePlaces);
        pager.goTo(1, false);
        pager.setListener(p -> {
            Mascot.setPaused(homeKe, p != 1);   // 看不见就让它歇着，省电
            hideKeyboard();
        });
        if (state != null && state.getString("camera") != null) cameraFile = new File(state.getString("camera"));
        trash = new Trash(new File(outputRoot(), ".最近删除")   /* 文件夹名，不翻译 */);
        listExec.execute(() -> trash.purgeExpired(System.currentTimeMillis()));   // 超过 30 天的彻底删掉
        unfinished = new Unfinished(new File(getNoBackupFilesDir(), "unfinished"));
        cleanCache();
        showHome();
        if (state != null && state.getBoolean("inSettings")) {
            showSettings();   // 换了外观，回到设置页
        } else {
            handleIntent(getIntent());
            checkLastCrash();
        }
    }

    /** 外观：dark（默认）/ light / system（跟随系统）。 */
    private boolean wantDark() {
        String t = prefs.getString("theme", "dark");
        if (t.equals("light")) return false;
        if (t.equals("system")) {
            return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        }
        return true;
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        // 跟随系统时，系统切换深浅色就重新画一遍界面（正在干活时先不打断，下次打开再换）
        if (!busy && wantDark() != DARK) recreate();
    }

    // ================= 闪退记录（只在手机里，最少够用） =================

    private static boolean crashInstalled;

    private File crashDir() {
        return new File(getFilesDir(), "crash");
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** 闪退时把出错的代码位置记到手机里，然后照常交给系统处理。 */
    private void installCrashLog() {
        final File dir = crashDir();
        listExec.execute(() -> CrashLog.prune(dir, System.currentTimeMillis()));
        if (crashInstalled) return;
        crashInstalled = true;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        final String ver = versionName();
        final android.content.SharedPreferences sp = prefs;   // 不抓着 Activity，免得内存泄漏
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            try {
                if (sp.getBoolean("crashLog", true)) {
                    long now = System.currentTimeMillis();
                    CrashLog.save(dir, CrashLog.format(e, ver, Build.VERSION.SDK_INT, now), now);
                }
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(th, e);
            else System.exit(2);
        });
    }

    /** 上次闪退了：轻轻提一句，告诉用户记录在哪。 */
    private void checkLastCrash() {
        long t = CrashLog.newest(crashDir());
        if (t <= prefs.getLong("crashSeen", 0)) return;
        prefs.edit().putLong("crashSeen", t).apply();
        new AlertDialog.Builder(this)
                .setTitle(L.t("启封上次意外退出了"))
                .setMessage(L.t("已经在手机里记下出错的代码位置（不含文件名和个人信息）。在「设置 → 闪退记录」里可以复制，发给开发者帮忙修复。"))
                .setPositiveButton(L.t("查看"), (d, w) -> showCrashLogs())
                .setNegativeButton(L.t("知道了"), null)
                .show();
    }

    /** 上次解到一半被系统关掉（没电、内存不够……）：半截文件夹看着像解完了，问要不要删。 */
    private void checkUnfinished() {
        if (askedUnfinished) return;
        listExec.execute(() -> {
            final List<File> left = unfinished.leftovers();
            if (left.isEmpty()) return;
            ui.post(() -> {
                // 正忙着（比如刚从微信打开文件）就先不打扰，下次回到启封再问
                if (askedUnfinished || !resumed || busy || screen != Screen.HOME || isFinishing()) return;
                askedUnfinished = true;
                String top = Environment.getExternalStorageDirectory().getPath() + "/";
                List<String> names = new ArrayList<>();
                for (File f : left) names.add("· " + (f.getPath().startsWith(top) ? f.getPath().substring(top.length()) : f.getPath()));
                new AlertDialog.Builder(this)
                        .setTitle(L.t("上次没解完"))
                        .setMessage(L.f("启封上次解压到一半被关掉了，这里面的文件不全：\n\n%s\n\n要删掉吗？会先放进「最近删除」，30 天内可以恢复。",
                                TextUtils.join("\n", names)))
                        .setPositiveButton(L.t("删除"), (d, w) -> moveToTrash(left, false, () -> {
                            if (screen == Screen.HOME) showHome();
                        }))
                        .setNegativeButton(L.t("留着"), (d, w) -> {
                            for (File f : left) unfinished.end(f);
                        })
                        .setNeutralButton(L.t("去看看"), (d, w) -> showResult(left.get(0)))
                        .show();
            });
        });
    }

    private void showCrashLogs() {
        final File dir = crashDir();
        String all = CrashLog.readAll(dir);
        if (all.isEmpty()) {
            toast(L.t("没有闪退记录"));
            return;
        }
        TextView t = text(all, 11, INK);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setPadding(px(20), px(6), px(20), px(6));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        new AlertDialog.Builder(this)
                .setTitle(L.t("闪退记录"))
                .setView(sv)
                .setPositiveButton(L.t("复制"), (d, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText(L.t("闪退记录"), all));
                    toast(L.t("已复制，可以粘贴发给开发者"));
                })
                .setNeutralButton(L.t("删除"), (d, w) -> {
                    CrashLog.clear(dir);
                    toast(L.t("已删除"));
                    if (screen == Screen.SETTINGS) showSettings();
                })
                .setNegativeButton(L.t("关闭"), null)
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (cameraFile != null) out.putString("camera", cameraFile.getAbsolutePath());   // 拍照时 App 可能被系统回收
        out.putBoolean("inSettings", screen == Screen.SETTINGS);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        if (busy && ovCancel != null) keepAlive();   // 趁还看得见赶紧启动，切走后系统就不让了
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        WorkService.clearDone(this);
        checkUnfinished();
        if (screen == Screen.HOME && !busy && menuLayer == null) showHome();
    }

    @Override
    protected void onDestroy() {
        cancel = true;
        ui.removeCallbacks(keepAliveLater);
        ui.removeCallbacks(askNotifyLater);
        if (keptAlive) WorkService.stop(this);
        exec.shutdownNow();
        listExec.shutdownNow();
        scanExec.shutdownNow();
        thumbExec.shutdownNow();
        if (isFinishing()) closeArchive();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (menuLayer != null) {
            closeMenu();
            return;
        }
        if (busy) return;
        if (screen == Screen.ARCHIVE) {
            if (archPicking) {
                archPicking = false;
                archPicked.clear();
                showArchive();
                return;
            }
            final File folderOf = archOutside && !archTemp ? archFile : null;
            closeArchive();
            if (folderOf != null) openFolderOf(folderOf);      // 从别的 App 打开的：回到文件所在的文件夹
            else if (archiveFrom == Screen.SOCIAL) showSocial();
            else if (archiveFrom == Screen.BIG) showBig();
            else if (archiveFrom == Screen.DUP) showDup();
            else showHome();
            return;
        }
        if ((screen == Screen.SOCIAL || screen == Screen.BIG) && picking) {
            stopPicking();
            return;
        }
        if (screen == Screen.DUP && dupData == null) {   // 还在扫：离开就停下，省电
            dupGen++;
            dupFresh = false;
        }
        if (screen == Screen.BIG && bigData == null) {
            bigGen++;
            bigFresh = false;
        }
        if (screen == Screen.TRASH || screen == Screen.SOCIAL || screen == Screen.SETTINGS
                || screen == Screen.BIG || screen == Screen.DUP) {
            showHome();
            return;
        }
        int p = pager.current();
        if (p == 0) {
            if (selecting) {
                exitSelecting();
            } else if (searching) {
                searching = false;
                query = "";
                hideKeyboard();
                refreshFiles();
            } else if (fmReturn != null && (fmDir.equals(fmReturnDir) || !FileOps.isInside(fmDir, fmReturnDir))) {
                backToList();
            } else if (!fmDir.equals(fmRoot) && fmDir.getParentFile() != null) {
                fmDir = fmDir.getParentFile();
                refreshFiles();
            } else {
                pager.goTo(1, true);
            }
        } else if (p == 2) {
            pager.goTo(1, true);
        } else {
            finish();
        }
    }

    @SuppressWarnings("deprecation")
    private void setupSystemBars() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int f = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(DARK ? 0 : f, f); // 深色底配浅色图标，浅色底配深色图标
            }
            w.setNavigationBarColor(Color.TRANSPARENT);
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!DARK) {
                f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 27) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            if (Build.VERSION.SDK_INT >= 27) {
                w.setNavigationBarColor(Color.TRANSPARENT);
            } else {
                w.setNavigationBarColor(BG);
            }
            w.getDecorView().setSystemUiVisibility(f);
        }
        w.setStatusBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = s.left;
                t = s.top;
                r = s.right;
                b = s.bottom;
            } else {
                l = in.getSystemWindowInsetLeft();
                t = in.getSystemWindowInsetTop();
                r = in.getSystemWindowInsetRight();
                b = in.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return in;
        });
    }

    // ================= 权限 =================

    /** 是否能直接管理手机里的文件（安卓 11 起是「所有文件访问权限」）。 */
    private boolean hasAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void askAllFiles() {
        new AlertDialog.Builder(this)
                .setTitle(L.t("开启「所有文件访问权限」"))
                .setMessage(L.t("开启后，启封才能打开「下载」「相册」「内部存储」里的文件，并在里面压缩、复制、移动。\n\n启封没有联网权限，文件只在你的手机上处理，不会传到任何地方。"))
                .setPositiveButton(L.t("去开启"), (d, w) -> requestAllFiles())
                .setNegativeButton(L.t("以后再说"), null)
                .show();
    }

    private void requestAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Exception e2) {
                    toast(L.t("请在系统设置 → 应用 → 启封里开启「所有文件访问权限」"));
                }
            }
        } else {
            pendingAfterPermission = this::showHome;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERM);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req != REQ_PERM) return;
        Runnable r = pendingAfterPermission;
        pendingAfterPermission = null;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
            if (r != null) r.run();
        } else {
            alert(L.t("需要存储权限"), L.t("解压和管理文件要用到手机存储，需要你允许存储权限。"));
        }
    }

    // ================= 打开压缩包 =================

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (ActivityNotFoundException e) {
            Intent g = new Intent(Intent.ACTION_GET_CONTENT);
            g.addCategory(Intent.CATEGORY_OPENABLE);
            g.setType("*/*");
            try {
                startActivityForResult(g, REQ_PICK);
            } catch (ActivityNotFoundException e2) {
                toast(L.t("手机上找不到文件选择器"));
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK && res == RESULT_OK && data != null && data.getData() != null) {
            openArchiveUri(data.getData(), false);
        } else if (req == REQ_IMPORT && res == RESULT_OK && data != null) {
            List<Uri> uris = new ArrayList<>();
            ClipData cd = data.getClipData();
            if (cd != null) {
                for (int i = 0; i < cd.getItemCount(); i++) {
                    Uri u = cd.getItemAt(i).getUri();
                    if (u != null) uris.add(u);
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            if (!uris.isEmpty()) importUris(uris);
        } else if (req == REQ_CAMERA) {
            File f = cameraFile;
            cameraFile = null;
            if (f != null) {
                if (res == RESULT_OK && f.length() > 0) {
                    scan(f);
                    toast(L.t("照片已存到「") + f.getParentFile().getName() + L.t("」"));
                } else {
                    f.delete();
                }
            }
            refreshFiles();
        }
    }

    @SuppressWarnings("deprecation")
    private void handleIntent(Intent in) {
        if (in == null) return;
        if (ACTION_GO.equals(in.getAction())) {
            String g = in.getStringExtra("go");
            setIntent(new Intent());
            if (busy || g == null) return;
            if (screen == Screen.ARCHIVE) closeArchive();
            picking = false;
            picked.clear();
            switch (g) {
                case "trash": showTrash(); break;
                case "social": openSocial(Social.Group.SOCIAL); break;
                case "big": openBig(); break;
                case "dup": openDup(); break;
                default: break;
            }
            return;
        }
        Uri u = null;
        if (Intent.ACTION_VIEW.equals(in.getAction())) {
            u = in.getData();
        } else if (Intent.ACTION_SEND.equals(in.getAction())) {
            u = Build.VERSION.SDK_INT >= 33
                    ? in.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class)
                    : in.getParcelableExtra(Intent.EXTRA_STREAM);
        }
        if (u == null) return;
        setIntent(new Intent());
        if (busy) {
            toast(L.t("正在忙，等一下再打开"));
            return;
        }
        openArchiveUri(u, true);
    }

    /**
     * 别的 App 送来的文件，如果本来就在手机的公共文件夹里，找出它在哪（这样不用复制，还能回到那个文件夹）。
     * 在微信自己的私有文件夹里的看不到，返回 null。
     */
    private File publicFile(Uri uri) {
        File storage = Environment.getExternalStorageDirectory();
        try (android.os.ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(uri, "r")) {
            if (fd == null) return null;
            String rel = FileOps.storagePath(android.system.Os.readlink("/proc/self/fd/" + fd.getFd()), storage.getName());
            if (rel == null) return null;
            File f = new File(storage, rel);
            if (!f.isFile() || !f.canRead() || f.length() != fd.getStatSize()) return null;
            File dir = f.getParentFile();
            return dir != null && dir.list() != null ? f : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void openFolderOf(File f) {
        openInFiles(Environment.getExternalStorageDirectory(), f.getParentFile(), L.t("手机内部存储"));
    }

    /** 先把文件复制到 App 缓存里，方便各种格式随机读取。outside：别的 App 送来的。 */
    private void openArchiveUri(Uri uri, boolean outside) {
        showWorking(L.t("正在读取…"), false);
        exec.execute(() -> {
            File tmp = new File(getCacheDir(), "in_" + System.currentTimeMillis());
            try {
                String name = queryName(uri);
                final File real = outside ? publicFile(uri) : null;
                if (real != null) {
                    boolean arc = Archives.detect(real, real.getName()) != Archives.Kind.UNKNOWN;
                    ui.post(() -> {
                        hideWorking();
                        if (arc) {
                            loadArchive(real, real.getName(), false);
                            archOutside = true;
                        } else {
                            toast(L.t("这不是压缩包，已打开它所在的文件夹"));
                            openFolderOf(real);
                        }
                    });
                    return;
                }
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(tmp)) {
                    if (in == null) throw new Archives.FriendlyException(L.t("读不到这个文件"));
                    byte[] buf = new byte[64 * 1024];
                    int r;
                    long since = 0;
                    while ((r = in.read(buf)) != -1) {
                        out.write(buf, 0, r);
                        if ((since += r) < 32L * 1024 * 1024) continue;
                        since = 0;                       // 每复制 32 MB 看一眼剩余空间，别把手机塞满
                        long left = tmp.getUsableSpace();
                        if (left > 0 && left < KEEP_FREE) throw new Archives.FriendlyException(L.t("手机存储空间不够了，清理一些再试。"));
                    }
                }
                // 「用其他应用打开」什么文件都可能送过来：不是压缩包就问要不要保存到手机
                boolean isArchive = Archives.detect(tmp, name) != Archives.Kind.UNKNOWN;
                ui.post(() -> {
                    hideWorking();
                    if (isDestroyed()) {      // 启封已经被划掉了，再弹窗会闪退
                        tmp.delete();
                        return;
                    }
                    if (isArchive) {
                        loadArchive(tmp, name, true);
                        archOutside = outside;
                    } else {
                        showReceived(tmp, name);
                    }
                });
            } catch (Throwable t) {
                tmp.delete();
                ui.post(() -> {
                    hideWorking();
                    alert(L.t("打不开这个文件"), describeOp(t));      // 还在接收，没开始解压
                });
            }
        });
    }

    /** 别的 App 送来的不是压缩包：可以保存到 Download/启封（微信、QQ 里的文件就能拿出来了）。 */
    private void showReceived(File tmp, String name) {
        saveDialog(TextUtils.isEmpty(name) ? tmp.getName() : name,
                L.t("这不是压缩包，启封解不开。\n\n可以把它保存到手机的 Download/启封 文件夹，以后在「文件管理」里随时能找到。"),
                n -> saveReceived(tmp, n), L.t("取消"), tmp::delete, tmp::delete);
    }

    /** 压缩包页点左上角箭头：文件还在微信这类 App 里，回不去它的文件夹，就问要不要改个名字存出来。 */
    private void leaveReceived() {
        saveDialog(archName, L.t("这个文件还在别的 App 里，启封进不去它的文件夹。可以改个名字，存到手机的 Download/启封 文件夹。"), n -> {
            File tmp = archFile;
            if (tmp == null) return;
            archFile = null;      // 先拿走，closeArchive 就不会删掉它
            closeArchive();
            showHome();
            saveReceived(tmp, n);
        }, L.t("直接返回"), this::handleBack, null);
    }

    /** 可以改名的「保存到手机」窗口。 */
    private void saveDialog(String name, String msg, Consumer<String> save, String noText, Runnable no, Runnable cancelled) {
        final String def = Archives.cleanName(Archives.realName(name));
        EditText et = field(L.t("文件名"), false);
        et.setText(def);
        int dot = def.lastIndexOf('.');
        et.setSelection(dot > 0 ? dot : def.length());
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(px(22), px(8), px(22), 0);
        wrap.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(L.t("保存到手机"))
                .setMessage(msg)
                .setView(wrap)
                .setPositiveButton(L.t("保存"), (d, w) -> {
                    String n = Archives.cleanName(et.getText().toString().trim());
                    save.accept(n.isEmpty() || n.equals(".") || n.equals("..") ? def : n);
                })
                .setNegativeButton(noText, (d, w) -> no.run())
                .setOnCancelListener(d -> {
                    if (cancelled != null) cancelled.run();
                })
                .show();
    }

    private void saveReceived(File tmp, String name) {
        if (Build.VERSION.SDK_INT <= 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingAfterPermission = () -> saveReceived(tmp, name);
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
            return;
        }
        showWorking(L.t("正在保存…"), false);
        exec.execute(() -> {
            File dir = outputRoot();
            File dst = null;
            try {
                if (!dir.mkdirs() && !dir.isDirectory()) throw new Archives.FriendlyException(L.t("建不了文件夹：") + dir.getName());
                long free = dir.getUsableSpace();
                if (free > 0 && tmp.length() > free - KEEP_FREE) throw new Archives.FriendlyException(L.t("手机存储空间不够了，清理一些再试。"));
                dst = FileOps.unique(dir, name);
                try (InputStream in = new java.io.FileInputStream(tmp); OutputStream out = new FileOutputStream(dst)) {
                    byte[] buf = new byte[256 * 1024];
                    int r;
                    while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
                }
                tmp.delete();
                MediaScannerConnection.scanFile(getApplicationContext(), new String[]{dst.getAbsolutePath()}, null, null);
                ui.post(() -> {
                    hideWorking();
                    toast(L.t("已保存到 Download/启封"));
                    openInFiles(dir, dir, L.t("我的文件夹"));
                });
            } catch (Throwable t) {
                if (dst != null) dst.delete();
                tmp.delete();
                ui.post(() -> {
                    hideWorking();
                    alert(L.t("没法保存"), describeOp(t));
                });
            }
        });
    }

    private String queryName(Uri uri) {
        String name = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst() && !c.isNull(0)) name = c.getString(0);
            } catch (Exception ignored) {
            }
        }
        if (TextUtils.isEmpty(name)) name = uri.getLastPathSegment();
        if (TextUtils.isEmpty(name)) name = L.t("文件");
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        return Archives.cleanName(name);
    }

    private void loadArchive(File f, String name, boolean temp) {
        if (!temp) {          // 点的是 part2 / .z01 / .002 这类中间分卷：换成第一卷
            f = Archives.firstVolume(f);
            name = f.getName();
        }
        closeArchive();
        if (screen != Screen.ARCHIVE) archiveFrom = screen;
        if (screen == Screen.ARCHIVE) showHome();
        archFile = f;
        archName = name;
        archTemp = temp;
        password = null;
        archPicking = false;
        archPicked.clear();
        listArchive();
    }

    private void closeArchive() {
        if (archTemp && archFile != null) archFile.delete();
        archOutside = false;
        archFile = null;
        archName = null;
        items = null;
        password = null;
    }

    private void listArchive() {
        if (archFile == null) return;
        showWorking(L.t("正在读取…"), false);
        final File f = archFile;
        final String name = archName;
        final char[] pw = password;
        exec.execute(() -> {
            try {
                Archives.Kind k = Archives.detect(f, name);
                if (k == Archives.Kind.UNKNOWN) {
                    throw new Archives.FriendlyException(L.t("这不是能解开的压缩包。\n目前支持：zip、7z、rar、tar、gz、bz2、xz。"));
                }
                List<Archives.Item> list;
                try (Archives.Engine e = Archives.open(f, name, k, pw)) {
                    list = e.list();
                }
                long tot = 0;
                boolean unknown = false;
                for (Archives.Item it : list) {
                    if (it.dir) continue;
                    if (it.size < 0) unknown = true;
                    else tot += it.size;
                }
                final long total = unknown ? -1 : tot;
                ui.post(() -> {
                    hideWorking();
                    if (f != archFile) return;
                    archKind = k;
                    items = list;
                    totalBytes = total;
                    showArchive();
                });
            } catch (Archives.NeedPasswordException ne) {
                ui.post(() -> {
                    hideWorking();
                    askPassword(ne.wrong, this::listArchive, this::closeArchive);
                });
            } catch (Throwable t) {
                ui.post(() -> {
                    hideWorking();
                    closeArchive();
                    alert(L.t("打不开这个压缩包"), splitAware(name, t));
                });
            }
        });
    }

    // ================= 解压 =================

    /** 解压到 outRoot 下面的一个新文件夹（Download/启封，或者压缩包所在的文件夹）。 */
    static final long KEEP_FREE = 300L * 1024 * 1024;       // 至少给手机留 300 MB
    static final long BOMB_MIN = 1024L * 1024 * 1024;       // 解压后超过 1 GB 才判断倍数
    static final int BOMB_RATIO = 100;                      // 解压后是压缩包 100 倍以上算离谱

    /** 压缩包大小（分卷的不好算，返回 -1 跳过倍数判断）。 */
    private long packedSize() {
        if (archFile == null || Archives.isSplitName(archName)) return -1;
        return archFile.length();
    }

    /** 解压后是压缩包的多少倍；不好判断返回 0。 */
    private long bombRatio() {
        long packed = packedSize();
        if (totalBytes < BOMB_MIN || packed <= 0) return 0;
        long r = totalBytes / packed;
        return r >= BOMB_RATIO ? r : 0;
    }

    private void startExtract(File outRoot) {
        startExtract(outRoot, false);
    }

    /** sizeOk：用户已经看过「大小离谱」提醒并选择继续。 */
    private void startExtract(File outRoot, boolean sizeOk) {
        if (archFile == null || items == null) return;
        if (Build.VERSION.SDK_INT <= 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingAfterPermission = () -> startExtract(outRoot, sizeOk);
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
            return;
        }
        final Set<String> only = archPicking && !archPicked.isEmpty() ? new HashSet<>(archPicked) : null;
        long need = totalBytes;
        if (only != null) {
            need = 0;
            for (Archives.Item it : items) {
                if (it.dir || !only.contains(it.path)) continue;
                if (it.size < 0) {
                    need = -1;
                    break;
                }
                need += it.size;
            }
        }
        if (password == null) {
            for (Archives.Item it : items) {
                if (it.encrypted && (only == null || only.contains(it.path))) {
                    askPassword(false, () -> startExtract(outRoot, sizeOk), null);
                    return;
                }
            }
        }
        outRoot.mkdirs();
        if (!outRoot.isDirectory()) {
            alert(L.t("没法保存"), L.t("建不了文件夹「") + outRoot.getName() + L.t("」。"));
            return;
        }
        // 解压前看大小：空间不够直接拦下；大得离谱（压缩炸弹）先提醒
        long free = outRoot.getUsableSpace();
        if (need > 0 && free > 0 && need > free - KEEP_FREE) {
            alert(L.t("手机空间不够"), L.t("解压后大约要 ") + fmtSize(need) + L.t("，手机只剩 ") + fmtSize(free)
                    + L.t(" 可用（还要给系统留一点）。\n\n先清理一些空间再解压。"));
            return;
        }
        long ratio = only == null ? bombRatio() : 0;
        if (ratio > 0 && !sizeOk) {
            new AlertDialog.Builder(this)
                    .setTitle(L.t("这个压缩包大小有点离谱"))
                    .setMessage(L.t("它只有 ") + fmtSize(packedSize()) + L.t("，解压后却有 ") + fmtSize(totalBytes)
                            + L.t("，是原来的 ") + ratio + L.t(" 倍。\n\n正常文件很少能压缩到这种程度，它可能是故意撑爆手机存储的「压缩炸弹」。")
                            + L.t("\n\n如果你确定来源可信，可以继续。解压中空间快满时，启封会自动停下。"))
                    .setPositiveButton(L.t("取消"), null)
                    .setNegativeButton(L.t("仍然解压"), (d, w) -> startExtract(outRoot, true))
                    .show();
            return;
        }
        final File out = uniqueDir(outRoot, Archives.baseName(archName));
        final File f = archFile;
        final String name = archName;
        final Archives.Kind k = archKind;
        final char[] pw = password;
        final long total = need;
        cancel = false;
        showWorking(L.t("正在解压…"), true);
        ovVerb = L.t("已解出");
        exec.execute(() -> {
            final long[] done = {0};
            final int[] count = {0};
            final String[] cur = {""};
            final long[] last = {0};
            final long[] sinceCheck = {0};
            final boolean[] lowSpace = {false};
            Archives.Progress p = new Archives.Progress() {
                @Override
                public boolean cancelled() {
                    return cancel || lowSpace[0];
                }

                @Override
                public void onFile(String n) {
                    cur[0] = n;
                    count[0]++;
                    tick();
                }

                @Override
                public void onBytes(long n) {
                    done[0] += n;
                    sinceCheck[0] += n;
                    if (sinceCheck[0] >= 32L * 1024 * 1024) {   // 每写 32 MB 看一眼剩余空间
                        sinceCheck[0] = 0;
                        long left = outRoot.getUsableSpace();
                        if (left > 0 && left < KEEP_FREE) lowSpace[0] = true;
                    }
                    tick();
                }

                private void tick() {
                    long now = SystemClock.uptimeMillis();
                    if (now - last[0] < 80) return;
                    last[0] = now;
                    final long d = done[0];
                    final int c = count[0];
                    final String s = cur[0];
                    ui.post(() -> updateWorking(d, total, c, s));
                }
            };
            unfinished.begin(out);
            try {
                if (!out.mkdirs() && !out.isDirectory()) {
                    throw new Archives.FriendlyException(L.t("建不了文件夹：") + out.getName());
                }
                try (Archives.Engine e = Archives.open(f, name, k, pw)) {
                    if (only != null) e.only = only::contains;
                    e.extract(out, p);
                }
                ui.post(() -> {
                    hideWorking();
                    toast(L.t("解压好了，共 ") + count[0] + L.t(" 个文件"));
                    closeArchive();
                    showResult(out);
                });
            } catch (Archives.NeedPasswordException ne) {
                deleteRecursive(out);
                ui.post(() -> {
                    hideWorking();
                    askPassword(ne.wrong, () -> startExtract(outRoot, sizeOk), null);
                });
            } catch (Throwable t) {
                if (Archives.findCancel(t) != null) {
                    deleteRecursive(out);
                    final boolean low = lowSpace[0];
                    final boolean lied = total > 0 && done[0] > total + total / 20;
                    ui.post(() -> {
                        hideWorking();
                        if (low) {
                            alert(L.t("空间快满了，已经停下"), L.t("手机剩余空间已经不到 ") + fmtSize(KEEP_FREE)
                                    + L.t("。为了不把手机塞满，启封停止了解压，并删掉了已经解出来的部分，空间已经还给你。")
                                    + (lied ? L.t("\n\n实际解出来的比压缩包自己声称的还大，这个压缩包很可疑，建议删掉。") : ""));
                        } else {
                            toast(L.t("已取消"));
                        }
                    });
                    return;
                }
                final int got = count[0];
                if (got <= 1) deleteRecursive(out);
                ui.post(() -> {
                    hideWorking();
                    if (isFinishing() || isDestroyed()) return;
                    if (got > 1) {
                        new AlertDialog.Builder(this)
                                .setTitle(L.t("没能全部解压"))
                                .setMessage(describe(t) + L.t("\n\n已经解出来的文件保留着。"))
                                .setPositiveButton(L.t("看看已解出的"), (d, w) -> {
                                    closeArchive();
                                    showResult(out);
                                })
                                .setNegativeButton(L.t("好"), null)
                                .show();
                    } else {
                        alert(L.t("解压失败"), splitAware(name, t));
                    }
                });
            } finally {
                unfinished.end(out);
            }
        });
    }

    // ---------- 批量解压 ----------

    private static boolean anyArchive(java.util.Collection<File> files) {
        for (File f : files) if (Archives.isArchiveName(f.getName()) && f.isFile()) return true;
        return false;
    }

    private void batchExtract(List<File> src) {
        if (Build.VERSION.SDK_INT <= 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingAfterPermission = () -> batchExtract(src);
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
            return;
        }
        final List<File> arcs = Batch.plan(src);
        if (arcs.isEmpty()) {
            toast(L.t("选中的里面没有压缩包"));
            return;
        }
        if (arcs.size() == 1) {      // 只有一个：照常打开，能先看里面有什么
            endPicking();
            loadArchive(arcs.get(0), arcs.get(0).getName(), false);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(L.f("%d 个压缩包，解压到哪里？", arcs.size()))
                .setItems(new String[]{L.t("各自压缩包的旁边"), "Download/启封", L.t("其他位置…")}, (d, i) -> {
                    if (i == 0) runBatch(jobs(arcs, null), null);
                    else if (i == 1) runBatch(jobs(arcs, outputRoot()), null);
                    else pickFolder(L.t("解压到哪里"), outputRoot(), dir -> runBatch(jobs(arcs, dir), null));
                })
                .setNegativeButton(L.t("取消"), null)
                .show();
    }

    /** root 为 null：解压到每个压缩包自己的旁边。 */
    private static List<Batch.Job> jobs(List<File> arcs, File root) {
        List<Batch.Job> out = new ArrayList<>();
        for (File f : arcs) out.add(new Batch.Job(f, root != null ? root : f.getParentFile()));
        return out;
    }

    private void endPicking() {
        selecting = false;
        selected.clear();
        picking = false;
        picked.clear();
    }

    private void runBatch(List<Batch.Job> jobs, char[] pw) {
        cancel = false;
        showWorking(L.t("正在解压…"), true);
        ovVerb = L.t("已解出");
        exec.execute(() -> {
            final long[] done = {0}, total = {-1}, last = {0};
            final int[] count = {0};
            Archives.Progress p = new Archives.Progress() {
                private String cur = "";

                @Override
                public boolean cancelled() {
                    return cancel;
                }

                @Override
                public void onFile(String n) {
                    cur = n;
                    count[0]++;
                    tick();
                }

                @Override
                public void onBytes(long n) {
                    done[0] += n;
                    tick();
                }

                private void tick() {
                    long now = SystemClock.uptimeMillis();
                    if (now - last[0] < 80) return;
                    last[0] = now;
                    final long d = done[0], t = total[0];
                    final int c = count[0];
                    final String s = cur;
                    ui.post(() -> updateWorking(d, t, c, s));
                }
            };
            Batch.run(jobs, pw, File::getUsableSpace, p, new Batch.Listener() {
                @Override
                public void onJob(int i, Batch.Job j, long t) {
                    done[0] = 0;
                    count[0] = 0;
                    total[0] = t;
                    ui.post(() -> {
                        if (overlay != null) ovTitle.setText(L.f("正在解压第 %d 个，共 %d 个", i + 1, jobs.size()));
                    });
                }

                @Override
                public void onFolder(File out, boolean working) {
                    if (working) unfinished.begin(out);
                    else unfinished.end(out);
                }
            });
            ui.post(() -> {
                hideWorking();
                if (isDestroyed()) return;
                endPicking();
                if (screen == Screen.SOCIAL) showSocial();
                else refreshFiles();
                batchResult(jobs);
            });
        });
    }

    private void batchResult(List<Batch.Job> jobs) {
        int ok = 0;
        Batch.Job first = null;
        List<Batch.Job> locked = new ArrayList<>();
        boolean wrong = false, stopped = false;
        List<String> bad = new ArrayList<>();
        for (Batch.Job j : jobs) {
            String why = null;
            switch (j.state) {
                case OK:
                    ok++;
                    if (first == null) first = j;
                    break;
                case NEED_PASSWORD: why = L.t("需要密码"); locked.add(j); break;
                case WRONG_PASSWORD: why = L.t("密码不对"); locked.add(j); wrong = true; break;
                case SUSPICIOUS: why = L.t("解压后大得离谱，没有解。确定可信的话，单独点开它"); break;
                case NO_SPACE: why = L.t("手机空间不够"); break;
                case FAILED: why = splitAware(j.file.getName(), j.error); break;
                default: stopped = true; why = L.t("没有解"); break;
            }
            if (why != null) bad.add("· " + j.file.getName() + "\n  " + why.replace("\n", " "));
        }
        StringBuilder msg = new StringBuilder();
        if (bad.isEmpty()) {
            msg.append(L.t("每个压缩包都放在自己的文件夹里。"));
        } else {
            msg.append(L.f("有 %d 个没解：", bad.size())).append("\n\n");
            msg.append(TextUtils.join("\n", bad.subList(0, Math.min(30, bad.size()))));
            if (bad.size() > 30) msg.append("\n…");
        }
        final File go = first == null ? null : ok == 1 ? first.out : first.root;
        final boolean w = wrong;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(stopped && ok == 0 ? L.t("已停下") : L.f("解压好了 %d 个", ok))
                .setMessage(msg)
                .setNegativeButton(L.t("好"), null);
        if (go != null) b.setPositiveButton(L.t("去看看"), (d, x) -> showResult(go));
        if (!locked.isEmpty()) {
            b.setNeutralButton(L.t("输入密码"), (d, x) -> askPassword(w, () -> {
                char[] pw = password;
                password = null;
                List<Batch.Job> again = new ArrayList<>();
                for (Batch.Job j : locked) again.add(new Batch.Job(j.file, j.root));
                runBatch(again, pw);
            }, null));
        }
        b.show();
    }

    /** 解压完打开结果：还在当前位置里就留在当前位置，否则去「我的文件夹」。 */
    private void showResult(File out) {
        if (fmRoot != null && FileOps.isInside(out, fmRoot)) openInFiles(fmRoot, out, fmRootName);
        else openInFiles(outputRoot(), out, L.t("我的文件夹"));
    }

    /** 分卷压缩包出错时，多半是分卷不全。 */
    private static String splitAware(String name, Throwable t) {
        if (!(t instanceof Archives.FriendlyException) && Archives.isSplitName(name) && Archives.findCancel(t) == null
                && !Archives.isNoSpace(t)) {
            return L.t(Archives.MISSING_PARTS);
        }
        return describe(t);
    }

    private void askPassword(boolean wrong, Runnable ok, Runnable onCancel) {
        if (isFinishing() || isDestroyed()) return;
        EditText et = field(L.t("输入密码"), true);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(px(22), px(8), px(22), 0);
        wrap.addView(et);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(wrong ? L.t("密码不对，再试一次") : L.t("这个压缩包有密码"))
                .setView(wrap)
                .setPositiveButton(L.t("确定"), (di, w) -> {
                    password = et.getText().toString().toCharArray();
                    ok.run();
                })
                .setNegativeButton(L.t("取消"), (di, w) -> {
                    if (onCancel != null) onCancel.run();
                })
                .setOnCancelListener(di -> {
                    if (onCancel != null) onCancel.run();
                })
                .create();
        showWithKeyboard(d, et);
    }

    // ================= 三页 =================

    private void showHome() {
        screen = Screen.HOME;
        if (pager.getParent() == null) setScreen(pager);
        refreshHome();
        refreshFiles();
        refreshPlaces();
    }

    private void refreshHome() {
        pageHome.removeAllViews();
        pageHome.addView(buildHome(), new FrameLayout.LayoutParams(-1, -1));
    }

    private void refreshPlaces() {
        pagePlaces.removeAllViews();
        pagePlaces.addView(buildPlaces(), new FrameLayout.LayoutParams(-1, -1));
    }

    private void refreshFiles() {
        saveScroll();   // 记住滚动位置，刷新或返回上一级时回到原处
        pageFiles.removeAllViews();
        pageFiles.addView(buildFiles(), new FrameLayout.LayoutParams(-1, -1));
    }

    private void saveScroll() {
        if (fmList != null && fmListDir != null && fmList.getChildCount() > 0) {
            fmReveal = false;      // 已经显示过了，之后就记用户自己滑到的位置
            fmScroll.put(fmListDir.getAbsolutePath(), new int[]{fmList.getFirstVisiblePosition(), fmList.getChildAt(0).getTop()});
        }
    }

    /** 在后台读文件夹；之前读过的先立刻显示旧内容，读完有变化再更新。 */
    private void loadDir(FrameLayout box) {
        final int gen = ++fmGen;
        final File dir = fmDir;
        final String key = dir.getAbsolutePath();
        final List<Entry> cached = fmCache.get(key);
        if (cached != null) {
            fillList(box, cached);
        } else {
            ui.postDelayed(() -> {   // 读得慢才转圈，读得快就不闪
                if (gen != fmGen || box.getChildCount() > 0) return;
                ProgressBar pb = new ProgressBar(this);
                pb.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
                box.addView(pb, new FrameLayout.LayoutParams(px(34), px(34), Gravity.CENTER));
            }, 150);
        }
        listExec.execute(() -> {
            List<Entry> l = listDir(dir);
            long sig = signature(l);
            ui.post(() -> {
                Long old = fmCacheSig.get(key);
                if (l != null) {
                    fmCache.put(key, l);
                    fmCacheSig.put(key, sig);
                }
                if (gen != fmGen || !dir.equals(fmDir)) return;
                if (cached == null || old == null || old != sig) fillList(box, l);
            });
        });
    }

    private static long signature(List<Entry> l) {
        if (l == null) return -1;
        long h = l.size();
        for (Entry e : l) h = h * 31 + e.name.hashCode() * 17L + e.time * 7 + e.size;
        return h;
    }

    /** 在文件管理页打开某个位置的某个文件夹，并滑过去。 */
    private void openInFiles(File rootDir, File dir, String rootName) {
        openInFiles(rootDir, dir, rootName, null, null);
    }

    private void openInFiles(File rootDir, File dir, String rootName, File mark, Screen from) {
        saveScroll();
        fmList = null;
        fmListDir = null;
        fmMark = mark;
        fmReveal = mark != null;
        fmReturn = from;
        fmReturnDir = dir;
        fmRoot = rootDir;
        fmDir = dir;
        fmRootName = rootName;
        searching = false;
        selecting = false;
        selected.clear();
        query = "";
        showHome();
        pager.goTo(0, true);
    }

    /** 打开文件所在的文件夹，滑到这个文件并标出来；返回时回到现在这个列表。 */
    private void showInFolder(File f) {
        File dir = f.getParentFile();
        if (dir == null || !f.exists()) {
            toast(L.t("这个文件已经不在了"));
            return;
        }
        File ext = Environment.getExternalStorageDirectory();
        boolean inside = FileOps.isInside(dir, ext);
        openInFiles(inside ? ext : dir, dir, inside ? L.t("内部存储") : dir.getName(), f, screen);
    }

    /** 回到跳过来之前的那个列表，还停在原来的位置。 */
    private void backToList() {
        Screen to = fmReturn;
        fmReturn = null;
        fmMark = null;
        fmReveal = false;
        searching = false;
        query = "";
        hideKeyboard();
        if (to == Screen.DUP) {
            showDup();
            return;
        }
        keepScroll = scrollOf(pickLv);
        if (to == Screen.BIG) showBig();
        else showSocial();
    }

    /** 在文件管理页里跳到某个文件夹（点路径、点左上角箭头）。 */
    private void goFolder(File dir) {
        if (!FileOps.isInside(dir, fmRoot)) {
            if (!hasAllFiles()) {
                askAllFiles();
                return;
            }
            File ext = Environment.getExternalStorageDirectory();
            boolean inside = FileOps.isInside(dir, ext);
            fmRoot = inside ? ext : dir;
            fmRootName = inside ? L.t("内部存储") : dir.getName();
        }
        fmDir = dir;
        searching = false;
        query = "";
        hideKeyboard();
        refreshFiles();
    }

    /** 上一级文件夹；已经到「内部存储」就没有了，返回 null。 */
    private File upFrom(File dir) {
        File up = dir.getParentFile(), ext = Environment.getExternalStorageDirectory();
        if (up == null || dir.equals(ext)) return null;
        return FileOps.isInside(up, ext) || !dir.equals(fmRoot) ? up : null;
    }

    /** 一段一段的路径，点哪段就去哪个文件夹。太长可以横着滑，先显示最后面。 */
    private View pathBar(boolean canJump) {
        File ext = Environment.getExternalStorageDirectory();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (File d : FileOps.crumbs(fmDir, FileOps.isInside(fmDir, ext) ? ext : fmRoot)) {
            boolean here = d.equals(fmDir);
            if (row.getChildCount() > 0) row.addView(text("›", 13, MUTED));
            TextView t = text(d.equals(ext) ? L.t("内部存储") : d.getName(), 13, here || !canJump ? MUTED : ACCENT);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            t.setMaxWidth(px(108));      // 名字很长也不把前面几段挤出屏幕，全名看上面的大标题
            t.setPadding(px(6), px(9), px(6), px(9));
            if (!here && canJump) {
                t.setBackground(ripple(round(Color.TRANSPARENT, 8, 0), fg(0x22)));
                t.setClickable(true);
                t.setOnClickListener(v -> goFolder(d));
            }
            row.addView(t);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent e) {      // 横着滑路径时，不要翻到首页去
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && (canScrollHorizontally(1) || canScrollHorizontally(-1))) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return super.dispatchTouchEvent(e);
            }
        };
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        hs.post(() -> hs.scrollTo(row.getWidth(), 0));
        return hs;
    }

    // ================= 页面：首页 =================

    private View buildHome() {
        LinearLayout col = vertical();
        col.setPadding(px(20), px(18), px(20), px(34));

        // 顶部：图标 + 名字
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        // 和桌面图标同一张图：底图 + 立体纸盒，裁成圆角方块
        ImageView logo = new ImageView(this) {
            @Override
            protected void onSizeChanged(int w, int h, int ow, int oh) {
                super.onSizeChanged(w, h, ow, oh);
                // 桌面图标只显示中间 72/108 的区域，这里同样放大裁切
                Drawable d = getDrawable();
                if (d == null || w == 0) return;
                float s = w / (d.getIntrinsicWidth() * 72f / 108f);
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.setScale(s, s);
                m.postTranslate(-d.getIntrinsicWidth() * 18f / 108f * s, -d.getIntrinsicHeight() * 18f / 108f * s);
                setImageMatrix(m);
            }
        };
        logo.setImageDrawable(new LayerDrawable(new Drawable[]{
                getDrawable(R.drawable.ic_launcher_background),
                getDrawable(R.drawable.ic_launcher_foreground)}));
        logo.setScaleType(ImageView.ScaleType.MATRIX);
        logo.setBackground(round(ACCENT, 15, 0));
        logo.setClipToOutline(true);
        logo.setElevation(px(4));
        head.addView(logo, new LinearLayout.LayoutParams(px(60), px(60)));
        LinearLayout names = vertical();
        names.addView(serif(L.t("启封"), 32, INK));
        names.addView(text(L.t("压缩包，一点就开"), 14, MUTED));
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        ((LinearLayout.LayoutParams) names.getLayoutParams()).leftMargin = px(14);
        ImageView gear = iconButton(R.drawable.ic_gear, v -> showSettings());
        gear.setContentDescription(L.t("设置"));
        head.addView(gear, new LinearLayout.LayoutParams(px(40), px(40)));
        homeKe = mascotOn() ? Mascot.home(this, dp, this::toast) : null;
        if (homeKe != null) {
            Mascot.setPaused(homeKe, pager.current() != 1);
            head.addView(homeKe);
        }
        col.addView(head);

        // 选择压缩包：带暖色的玻璃卡片，四角结了一层霜；图标、标题、说明都居中
        LinearLayout big = vertical();
        big.setGravity(Gravity.CENTER);
        big.setPadding(px(16), px(18), px(16), px(18));
        big.setBackground(ripple(new FrostDrawable(new GlassDrawable(px(24), Math.max(1f, dp), 0x4DD97757, 0x1AD97757),
                px(24), dp, DARK), fg(0x22)));
        big.setClickable(true);
        ImageView plus = icon(R.drawable.ic_plus, ON_ACCENT, 50);
        plus.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        plus.setPadding(px(13), px(13), px(13), px(13));
        GradientDrawable dot = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFE8906F, ACCENT});
        dot.setShape(GradientDrawable.OVAL);
        dot.setStroke(Math.max(1, px(0.8f)), fg(0x40));
        plus.setBackground(dot);
        plus.setElevation(px(6));
        big.addView(plus);
        TextView bt = text(L.t("选择压缩包"), 20, INK);
        bt.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        bt.setGravity(Gravity.CENTER);
        big.addView(bt, margins(-1, -2, 0, 12, 0, 0));
        TextView bs = text(L.t("从手机文件里挑一个"), 13, ink(0xCC));
        bs.setGravity(Gravity.CENTER);
        big.addView(bs, margins(-1, -2, 0, 3, 0, 0));
        big.setOnClickListener(v -> pickFile());
        pressable(big);
        col.addView(big, margins(-1, -2, 0, 20, 0, 0));

        // 两个入口：也可以左右滑
        LinearLayout tiles = new LinearLayout(this);
        tiles.addView(tile(R.drawable.ic_folder, L.t("文件管理"), L.t("‹ 右滑也能进"), () -> pager.goTo(0, true)),
                new LinearLayout.LayoutParams(0, -2, 1));
        View gap = new View(this);
        tiles.addView(gap, new LinearLayout.LayoutParams(px(10), 1));
        tiles.addView(tile(R.drawable.ic_phone, L.t("位置"), L.t("左滑也能进 ›"), () -> pager.goTo(2, true)),
                new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(tiles, margins(-1, -2, 0, 12, 0, 0));

        TextView hint = text(L.t("支持 zip、7z、rar、tar、gz、bz2、xz。在微信、QQ 里收到压缩包，点「用其他应用打开」→ 选「启封」也能直接解压。"), 12.5f, MUTED);
        hint.setLineSpacing(px(3), 1f);
        col.addView(hint, margins(-1, -2, 2, 12, 2, 0));

        LinearLayout sh = new LinearLayout(this);
        sh.setGravity(Gravity.BOTTOM);
        sh.addView(serif(L.t("已解压"), 18, INK));
        TextView path = text(L.t("Download/启封"), 12, MUTED);
        path.setGravity(Gravity.END);
        sh.addView(path, new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(sh, margins(-1, -2, 0, 22, 0, 10));

        List<File> dirs = listOutputDirs();
        if (dirs.isEmpty()) {
            TextView empty = text(L.t("还没有解压过东西。\n解压出来的文件都放在手机的 Download/启封 文件夹里。"), 13, MUTED);
            empty.setGravity(Gravity.CENTER);
            empty.setLineSpacing(px(4), 1f);
            empty.setPadding(px(16), px(24), px(16), px(24));
            empty.setBackground(glass(16));
            col.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        } else {
            List<Row> rows = new ArrayList<>();
            for (File d : dirs) {
                rows.add(new Row("📁", d.getName(), fmtDate(d.lastModified()), childCount(d) + L.t(" 项"), d));
            }
            ListView lv = list(rows,
                    r -> openInFiles(outputRoot(), (File) r.tag, L.t("我的文件夹")),
                    r -> confirmDelete(Collections.singletonList((File) r.tag), this::showHome));
            FrameLayout holder = new FrameLayout(this);
            holder.addView(lv, new FrameLayout.LayoutParams(-1, -2));
            col.addView(holder, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        return col;
    }

    private View tile(int icon, String title, String sub, Runnable click) {
        LinearLayout t = new LinearLayout(this);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(px(12), px(12), px(10), px(12));
        t.setBackground(ripple(glass(16), fg(0x1A)));
        t.setClickable(true);
        t.setOnClickListener(v -> click.run());
        pressable(t);
        t.addView(badge(icon, icon == R.drawable.ic_folder ? ACCENT : 0xFF5E7FD6, 34));
        LinearLayout c = vertical();
        TextView tt = text(title, 15, INK);
        tt.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(tt);
        c.addView(text(sub, 11.5f, MUTED));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = px(10);
        t.addView(c, lp);
        return t;
    }

    // ================= 页面：位置 =================

    @SuppressWarnings("deprecation")
    private View buildPlaces() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = vertical();
        col.setPadding(px(16), px(6), px(16), px(40));
        sv.addView(col);

        TextView small = text(L.t("浏览"), 15, MUTED);
        small.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(small, new LinearLayout.LayoutParams(-1, px(44)));
        col.addView(largeTitle(L.t("位置")));
        col.addView(text(L.t("选一个地方打开，可以解压、压缩、整理文件"), 13, MUTED), margins(-1, -2, 0, 2, 0, 18));

        File ext = Environment.getExternalStorageDirectory();
        File out = outputRoot();
        File dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
        File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);

        col.addView(sectionLabel(L.t("位置")));
        LinearLayout group = vertical();
        group.setBackground(glass(14));
        group.setClipToOutline(true);
        group.addView(placeRow(R.drawable.ic_folder, ACCENT, L.t("我的文件夹"), L.t("Download/启封 · 解压出来的都在这"),
                null, () -> openInFiles(out, out, L.t("我的文件夹"))));
        group.addView(divider(58));
        group.addView(placeRow(R.drawable.ic_image, 0xFF3FA79B, L.t("相册"), L.t("相机拍的照片和视频"),
                null, () -> openPlace(dcim, L.t("相册"))));
        group.addView(divider(58));
        group.addView(placeRow(R.drawable.ic_download, 0xFF4F82E0, L.t("下载"), L.t("浏览器、App 下载的文件"),
                null, () -> openPlace(dl, L.t("下载"))));
        group.addView(divider(58));
        String cap = "";
        float used = -1;
        try {
            StatFs fs = new StatFs(ext.getAbsolutePath());
            long total = fs.getTotalBytes(), free = fs.getAvailableBytes();
            cap = L.t("已用 ") + fmtSize(total - free) + L.t("，共 ") + fmtSize(total);
            used = total > 0 ? (float) (total - free) / total : -1;
        } catch (Exception ignored) {
        }
        group.addView(placeRow(R.drawable.ic_phone, 0xFF77746D, L.t("手机内部存储"), cap,
                used >= 0 ? used : null, () -> openPlace(ext, L.t("内部存储"))));
        col.addView(group);

        LinearLayout gs = vertical();
        gs.setBackground(glass(14));
        gs.setClipToOutline(true);
        gs.addView(placeRow(R.drawable.ic_chat, 0xFF3FA36B, L.t("社交文件"), L.t("微信、QQ、Telegram、X 等存到手机的文件"),
                null, () -> openSocial(Social.Group.SOCIAL)));
        gs.addView(divider(58));
        gs.addView(placeRow(R.drawable.ic_cloud, 0xFF3B8FD9, L.t("网盘下载"), L.t("百度网盘、阿里云盘、夸克等下载到手机的文件"),
                null, () -> openSocial(Social.Group.CLOUD)));
        col.addView(gs, margins(-1, -2, 0, 14, 0, 0));

        LinearLayout gt = vertical();
        gt.setBackground(glass(14));
        gt.setClipToOutline(true);
        gt.addView(placeRow(R.drawable.ic_bars, 0xFF4F7FD9, L.t("大文件"), L.t("找出最占空间的文件"), null, this::openBig));
        gt.addView(divider(58));
        gt.addView(placeRow(R.drawable.ic_copy, 0xFF9A6FD0, L.t("重复文件"), L.t("内容完全一样的文件，只留一份"), null, this::openDup));
        col.addView(gt, margins(-1, -2, 0, 14, 0, 0));

        LinearLayout g2 = vertical();
        g2.setBackground(glass(14));
        g2.setClipToOutline(true);
        int tn = trash.list().size();
        g2.addView(placeRow(R.drawable.ic_trash, 0xFF8A877F, L.t("最近删除"),
                tn == 0 ? L.t("删掉的东西会在这里放 30 天") : tn + L.t(" 项 · 30 天后自动彻底删除"), null, this::showTrash));
        col.addView(g2, margins(-1, -2, 0, 14, 0, 0));

        if (!hasAllFiles()) {
            col.addView(permissionCard(), margins(-1, -2, 0, 18, 0, 0));
        }

        TextView foot = text(L.t("🔒 启封不联网，文件只在你的手机上处理"), 12, MUTED);
        foot.setGravity(Gravity.CENTER);
        col.addView(foot, margins(-1, -2, 0, 22, 0, 0));
        return sv;
    }

    private void openPlace(File dir, String name) {
        if (!hasAllFiles()) {
            askAllFiles();
            return;
        }
        openInFiles(dir, dir, name);
    }

    private View placeRow(int icon, int color, String title, String sub, Float used, Runnable click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), px(11), px(12), px(11));
        r.setMinimumHeight(px(62));
        r.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), fg(0x14)));
        r.setClickable(true);
        r.setOnClickListener(v -> click.run());
        r.addView(badge(icon, color, 32));
        LinearLayout c = vertical();
        c.addView(text(title, 16, INK));
        if (!TextUtils.isEmpty(sub)) c.addView(text(sub, 12, MUTED), margins(-1, -2, 0, 1, 0, 0));
        if (used != null) {
            // 容量条
            LinearLayout bar = new LinearLayout(this);
            bar.setBackground(round(fg(0x24), 2, 0));
            bar.setClipToOutline(true);
            View fill = new View(this);
            fill.setBackground(round(ACCENT, 2, 0));
            float u = Math.max(0.02f, Math.min(1f, used));
            bar.addView(fill, new LinearLayout.LayoutParams(0, -1, u));
            bar.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f - u + 0.0001f));
            c.addView(bar, margins(-1, px(4), 0, 7, 8, 0));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = px(12);
        r.addView(c, lp);
        r.addView(icon(R.drawable.ic_chevron_right, ink(0x66), 18));
        return r;
    }

    private View permissionCard() {
        LinearLayout card = vertical();
        card.setBackground(glass(14));
        card.setPadding(px(16), px(14), px(16), px(14));
        TextView t = text(L.t("还没开启「所有文件访问权限」"), 15, INK);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t);
        TextView s = text(L.t("开启后才能打开「下载」「相册」「内部存储」。启封没有联网权限，文件不会离开手机。"), 12.5f, MUTED);
        s.setLineSpacing(px(2), 1f);
        card.addView(s, margins(-1, -2, 0, 4, 0, 0));
        TextView b = button(L.t("去开启"), true);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setOnClickListener(v -> requestAllFiles());
        card.addView(b, margins(-1, px(42), 0, 12, 0, 0));
        return card;
    }

    // ================= 页面：文件管理 =================

    static final class Entry {
        final File f;
        final String name, ext;
        final boolean dir;
        final long size, time;

        Entry(File f, boolean dir, long size, long time) {
            this.f = f;
            this.name = f.getName();
            this.dir = dir;
            this.size = size;
            this.time = time;
            int dot = name.lastIndexOf('.');
            this.ext = !dir && dot > 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        }
    }

    /** 列出文件夹（隐藏 . 开头的文件）。读不了返回 null。 */
    private static List<Entry> listDir(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        List<Entry> out = new ArrayList<>(fs.length);
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            try {
                BasicFileAttributes a = Files.readAttributes(f.toPath(), BasicFileAttributes.class);
                out.add(new Entry(f, a.isDirectory(), a.size(), a.lastModifiedTime().toMillis()));
            } catch (Exception e) {
                out.add(new Entry(f, f.isDirectory(), f.length(), f.lastModified()));
            }
        }
        return out;
    }

    private Comparator<Entry> sorter() {
        Collator coll = Collator.getInstance(Locale.CHINA);
        Comparator<Entry> byName = (a, b) -> coll.compare(a.name, b.name);
        Comparator<Entry> dirsFirst = (a, b) -> Boolean.compare(b.dir, a.dir);
        switch (sortMode) {
            case 1: return dirsFirst.thenComparing(byName);
            case 2: return (a, b) -> Long.compare(b.time, a.time);
            case 3: return dirsFirst.thenComparing((a, b) -> a.ext.compareTo(b.ext)).thenComparing(byName);
            case 4: return dirsFirst.thenComparing((a, b) -> a.dir ? coll.compare(a.name, b.name) : Long.compare(b.size, a.size));
            default: return dirsFirst.thenComparing((a, b) -> Long.compare(b.time, a.time));
        }
    }

    private void applyFilterSort() {
        fmShown.clear();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (Entry e : fmAll) {
            if (q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q)) fmShown.add(e);
        }
        fmShown.sort(sorter());
        if (fmAdapter != null) fmAdapter.notifyDataSetChanged();
    }

    private View buildFiles() {
        File out = outputRoot();
        if (fmRoot == null) {
            fmRoot = out;
            fmDir = out;
            fmRootName = L.t("我的文件夹");
        }
        if (fmRoot.equals(out) && !out.exists()) out.mkdirs();
        if (fmDir == null || !fmDir.isDirectory() || !FileOps.isInside(fmDir, fmRoot)) fmDir = fmRoot;
        boolean atRoot = fmDir.equals(fmRoot);
        selected.removeIf(f -> !f.exists());

        FrameLayout page = new FrameLayout(this);
        LinearLayout col = vertical();
        col.setPadding(px(16), px(6), px(16), 0);
        page.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // 顶部导航
        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        if (selecting) {
            nav.addView(navText(L.t("全选"), false, v -> {
                if (selected.size() == fmShown.size()) selected.clear();
                else for (Entry e : fmShown) selected.add(e.f);
                fmAdapter.notifyDataSetChanged();
                updateSelectionUi();
            }));
            nav.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            nav.addView(navText(L.t("完成"), true, v -> exitSelecting()));
        } else {
            File parent = upFrom(fmDir);
            if (parent == null) {
                nav.addView(text(L.t("压缩管理"), 15, MUTED));
            } else {
                View back = glassBack(() -> goFolder(parent));      // 上一级叫什么，下面的路径里有
                back.setContentDescription(L.t("上一级"));
                nav.addView(back);
            }
            nav.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            nav.addView(iconButton(R.drawable.ic_search, v -> {
                searching = !searching;
                query = "";
                refreshFiles();
            }));
            nav.addView(iconButton(R.drawable.ic_rename, v -> {
                selecting = true;
                selected.clear();
                refreshFiles();
            }));
        }
        col.addView(nav, new LinearLayout.LayoutParams(-1, px(44)));

        fmTitle = largeTitle(atRoot ? fmRootName : fmDir.getName());
        fmTitle.setSingleLine(true);
        fmTitle.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        col.addView(fmTitle);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.leftMargin = -px(6);      // 每段文字自己带了边距，往左挪回来和标题对齐
        col.addView(pathBar(!selecting), plp);
        if (fmReturn != null && !selecting) {
            LinearLayout ret = new LinearLayout(this);
            ret.setGravity(Gravity.CENTER);
            ret.setPadding(px(8), 0, px(14), 0);
            ret.setBackground(ripple(glass(18), fg(0x22)));
            ret.addView(icon(R.drawable.ic_chevron_left, ACCENT, 20));
            ret.addView(text(L.t("回到刚才的列表"), 13.5f, ACCENT));
            ret.setClickable(true);
            ret.setOnClickListener(v -> backToList());
            col.addView(ret, margins(-2, px(36), 0, 4, 0, 0));
        }

        if (searching) col.addView(searchField(), margins(-1, px(40), 0, 12, 0, 0));

        // 排序：苹果风格的分段按钮
        fmSegments = new LinearLayout(this);
        fmSegments.setBackground(round(fg(0x1A), 10, 0));
        fmSegments.setPadding(px(2), px(2), px(2), px(2));
        for (int i = 0; i < SORTS.length; i++) {
            final int m = i;
            TextView s = text(L.t(SORTS[i]), 13, MUTED);
            s.setGravity(Gravity.CENTER);
            s.setClickable(true);
            s.setOnClickListener(v -> {
                sortMode = m;
                updateSegments();
                applyFilterSort();
                if (fmList != null) fmList.setSelection(0);
            });
            fmSegments.addView(s, new LinearLayout.LayoutParams(0, -1, 1));
        }
        updateSegments();
        col.addView(fmSegments, margins(-1, px(34), 0, fmReturn != null || searching ? 12 : 4, 0, 10));

        if (!hasAllFiles() && !fmRoot.equals(out)) {
            TextView warn = text(L.t("还没开启「所有文件访问权限」，这里可能看不全。点这里去开启 ›"), 12.5f, ACCENT);
            warn.setPadding(px(12), px(9), px(12), px(9));
            warn.setBackground(ripple(round(0x1FD97757, 10, 0), fg(0x22)));
            warn.setClickable(true);
            warn.setOnClickListener(v -> askAllFiles());
            col.addView(warn, margins(-1, -2, 0, 0, 0, 10));
        }

        FrameLayout listBox = new FrameLayout(this);
        col.addView(listBox, margins(-1, 0, 0, 0, 0, selecting ? 96 : 34, 1));
        fmList = null;
        fmAdapter = null;
        fmListDir = null;
        fmAll.clear();
        fmShown.clear();

        if (selecting) {
            page.addView(selectionBar(), bottomLp(-1, -2, 16, 36));
            updateSelectionUi();
        } else {
            View fab = fab();
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(56), px(56), Gravity.BOTTOM | Gravity.END);
            lp.rightMargin = px(22);
            lp.bottomMargin = px(44);
            page.addView(fab, lp);
        }
        loadDir(listBox);
        return page;
    }

    private void fillList(FrameLayout box, List<Entry> list) {
        int[] sc;
        if (fmList != null && fmList.getParent() == box && fmList.getChildCount() > 0) {
            sc = new int[]{fmList.getFirstVisiblePosition(), fmList.getChildAt(0).getTop()};
        } else {
            sc = fmScroll.get(fmDir.getAbsolutePath());
        }
        box.removeAllViews();
        fmAll.clear();
        if (list != null) fmAll.addAll(list);
        fmListDir = fmDir;
        if (list == null || list.isEmpty()) {
            fmList = null;
            fmAdapter = null;
            fmShown.clear();
            LinearLayout empty = vertical();
            empty.setGravity(Gravity.CENTER);
            empty.addView(icon(R.drawable.ic_folder, ink(0x55), 54));
            TextView et = text(list == null ? L.t("这个文件夹打不开\n（系统不让访问，或者没有权限）") : L.t("空文件夹\n点右下角 ＋ 可以新建或导入"), 14, MUTED);
            et.setGravity(Gravity.CENTER);
            et.setLineSpacing(px(3), 1f);
            empty.addView(et, margins(-2, -2, 0, 10, 0, 0));
            box.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        } else {
            fmAdapter = new FileAdapter();
            applyFilterSort();
            fmList = new FastList(this, px(FAST_BAR));
            fmList.setAdapter(fmAdapter);
            fmList.setDivider(null);
            fmList.setSelector(new ColorDrawable(Color.TRANSPARENT));
            fmList.setBackground(glass(14));
            fmList.setClipToOutline(true);
            fmList.setVerticalScrollBarEnabled(false);
            fmList.setFastScrollEnabled(fmShown.size() > 80);
            fmList.setOnItemClickListener((p, v, pos, id) -> onEntryTap(fmShown.get(pos)));
            fmList.setOnItemLongClickListener((p, v, pos, id) -> {
                if (!selecting) {
                    selecting = true;
                    selected.clear();
                    selected.add(fmShown.get(pos).f);
                    refreshFiles();
                }
                return true;
            });
            fmList.setClipToPadding(false);
            final ListView lv = fmList;
            lv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> lv.post(() -> keepClearOfFab(lv, box)));
            box.addView(fmList, new FrameLayout.LayoutParams(-1, -2));
            int mark = -1;
            if (fmReveal) for (int i = 0; i < fmShown.size(); i++) if (fmShown.get(i).f.equals(fmMark)) mark = i;
            if (mark >= 0) fmList.setSelectionFromTop(mark, px(80));
            else if (sc != null) fmList.setSelectionFromTop(sc[0], sc[1]);
        }
        updateSelectionUi();
    }

    /** 文件多到会被右下角的 ＋ 挡住时，底下留一截空，最后一个文件才能滑上来点到。 */
    private void keepClearOfFab(ListView lv, View box) {
        int n = lv.getChildCount();
        if (n == 0) return;
        boolean covered = !selecting && (n < lv.getCount()
                || lv.getChildAt(n - 1).getBottom() - lv.getChildAt(0).getTop() > box.getHeight() - px(70));
        int pad = covered ? px(76) : 0;
        if (lv.getPaddingBottom() != pad) lv.setPadding(0, 0, 0, pad);
    }

    private FrameLayout.LayoutParams bottomLp(int w, int h, int side, int bottom) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, Gravity.BOTTOM);
        lp.leftMargin = lp.rightMargin = px(side);
        lp.bottomMargin = px(bottom);
        return lp;
    }

    private void updateSegments() {
        if (fmSegments == null) return;
        for (int i = 0; i < fmSegments.getChildCount(); i++) {
            TextView s = (TextView) fmSegments.getChildAt(i);
            boolean on = i == sortMode;
            s.setTextColor(on ? INK : MUTED);
            s.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            s.setBackground(on ? round(fg(0x3D), 8, 0) : null);
        }
    }

    private View searchField() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout cap = new LinearLayout(this);
        cap.setGravity(Gravity.CENTER_VERTICAL);
        cap.setBackground(round(fg(0x1F), 10, 0));
        cap.setPadding(px(10), 0, px(8), 0);
        cap.addView(icon(R.drawable.ic_search, MUTED, 18));
        EditText et = new EditText(this);
        et.setBackground(null);
        et.setHint(L.t("搜索这个文件夹"));
        et.setHintTextColor(ink(0x88));
        et.setTextColor(INK);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        et.setSingleLine(true);
        et.setPadding(px(8), 0, 0, 0);
        et.setText(query);
        et.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString();
                applyFilterSort();
            }
        });
        cap.addView(et, new LinearLayout.LayoutParams(0, -1, 1));
        box.addView(cap, new LinearLayout.LayoutParams(0, -1, 1));
        TextView cancelBtn = navText(L.t("取消"), false, v -> {
            searching = false;
            query = "";
            hideKeyboard();
            refreshFiles();
        });
        cancelBtn.setPadding(px(12), 0, px(2), 0);
        box.addView(cancelBtn, new LinearLayout.LayoutParams(-2, -1));
        et.requestFocus();
        ui.postDelayed(() -> {
            InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(et, 0);
        }, 150);
        return box;
    }

    private void onEntryTap(Entry e) {
        if (selecting) {
            if (!selected.remove(e.f)) selected.add(e.f);
            fmAdapter.notifyDataSetChanged();
            updateSelectionUi();
            return;
        }
        if (e.dir) {
            saveScroll();
            fmScroll.remove(e.f.getAbsolutePath());   // 进新文件夹从顶上开始
            fmDir = e.f;
            searching = false;
            query = "";
            hideKeyboard();
            refreshFiles();
        } else if (Archives.isArchiveName(e.name)) {
            loadArchive(e.f, e.name, false);
        } else {
            openExternal(e.f);
        }
    }

    private void exitSelecting() {
        selecting = false;
        selected.clear();
        refreshFiles();
    }

    private void updateSelectionUi() {
        if (!selecting) return;
        if (fmTitle != null) fmTitle.setText(selected.isEmpty() ? L.t("选择项目") : L.t("已选 ") + selected.size() + L.t(" 项"));
        if (fmBar != null) {
            boolean any = !selected.isEmpty();
            fmExtract.setVisibility(anyArchive(selected) ? View.VISIBLE : View.GONE);
            for (int i = 0; i < fmBar.getChildCount(); i++) {
                View b = fmBar.getChildAt(i);
                b.setEnabled(any);
                b.setAlpha(any ? 1f : 0.35f);
            }
        }
    }

    private View fmExtract;

    private View selectionBar() {
        fmBar = new LinearLayout(this);
        fmBar.setBackground(round(MENU, 18, fg(0x24)));
        fmBar.setElevation(px(10));
        fmBar.setPadding(px(4), px(6), px(4), px(6));
        fmExtract = barButton(R.drawable.ic_unzip, L.t("解压"), ACCENT, () -> batchExtract(new ArrayList<>(selected)));
        fmExtract.setVisibility(anyArchive(selected) ? View.VISIBLE : View.GONE);   // 选了压缩包才出现
        fmBar.addView(fmExtract, new LinearLayout.LayoutParams(0, -2, 1));
        fmBar.addView(barButton(R.drawable.ic_compress, L.t("压缩"), INK, () -> compressDialog(new ArrayList<>(selected))), new LinearLayout.LayoutParams(0, -2, 1));
        fmBar.addView(barButton(R.drawable.ic_copy, L.t("复制"), INK, () -> setClip(new ArrayList<>(selected), false)), new LinearLayout.LayoutParams(0, -2, 1));
        fmBar.addView(barButton(R.drawable.ic_cut, L.t("剪切"), INK, () -> setClip(new ArrayList<>(selected), true)), new LinearLayout.LayoutParams(0, -2, 1));
        fmBar.addView(barButton(R.drawable.ic_share, L.t("分享"), INK, () -> share(new ArrayList<>(selected))), new LinearLayout.LayoutParams(0, -2, 1));
        fmBar.addView(barButton(R.drawable.ic_trash, L.t("删除"), RED, () -> confirmDelete(new ArrayList<>(selected), this::exitSelecting)), new LinearLayout.LayoutParams(0, -2, 1));
        return fmBar;
    }

    private View barButton(int icon, String label, int color, Runnable click) {
        LinearLayout b = vertical();
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, px(6), 0, px(4));
        GradientDrawable shape = round(Color.TRANSPARENT, 12, 0);
        b.setBackground(ripple(shape, fg(0x1A)));
        b.setClickable(true);
        b.setOnClickListener(v -> click.run());
        b.addView(icon(icon, color, 22));
        TextView t = text(label, 11, color);
        b.addView(t, margins(-2, -2, 0, 3, 0, 0));
        return b;
    }

    private final class FileAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return fmShown.size();
        }

        @Override
        public Object getItem(int i) {
            return fmShown.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = makeFileRow();
            FileHolder h = (FileHolder) v.getTag();
            Entry e = fmShown.get(i);
            h.entry = e;
            bindIcon(h, e);
            h.name.setText(e.name);
            h.meta.setText(e.dir ? fmtDate(e.time) : fmtSize(e.size) + " · " + fmtDate(e.time));
            h.check.setVisibility(selecting ? View.VISIBLE : View.GONE);
            h.more.setVisibility(selecting ? View.GONE : View.VISIBLE);
            if (selecting) {
                boolean on = selected.contains(e.f);
                GradientDrawable c = new GradientDrawable();
                c.setShape(GradientDrawable.OVAL);
                c.setColor(on ? ACCENT : Color.TRANSPARENT);
                c.setStroke(px(1.5f), on ? ACCENT : ink(0x66));
                h.check.setBackground(c);
                h.check.setText(on ? "✓" : "");
            }
            h.line.setVisibility(i == fmShown.size() - 1 ? View.INVISIBLE : View.VISIBLE);
            boolean mark = e.f.equals(fmMark);
            if (mark != h.marked) {
                h.marked = mark;
                v.setBackground(ripple(new ColorDrawable(mark ? 0x33D97757 : Color.TRANSPARENT), fg(0x14)));
            }
            // 有快速滑条时，把三个点往左让，不和滑条抢位置
            v.setPadding(0, 0, ((ListView) parent).isFastScrollEnabled() ? px(FAST_BAR) : 0, 0);
            return v;
        }
    }

    private static final int FAST_BAR = 24;      // 快速滑条占的宽度（dp）

    /**
     * 右边带快速滑条的列表。系统把右边 48dp 从上到下都算成滑条（没显示出来时也算），
     * 三个点正好在里面，手指稍微一动就变成拖滑条。这里让滑条只管最右边的一窄条。
     */
    private static final class FastList extends ListView {
        private final int bar;
        private boolean besideBar;      // 这次按下的地方在滑条旁边，不是滑条上

        FastList(Context c, int bar) {
            super(c);
            this.bar = bar;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                float fromRight = getWidth() - e.getX();
                besideBar = fromRight > bar && fromRight < bar * 4;
            }
            return super.dispatchTouchEvent(e);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            return away(e, super::onInterceptTouchEvent);
        }

        @SuppressLint("ClickableViewAccessibility")      // 点击照样由 ListView 处理
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            return away(e, super::onTouchEvent);
        }

        /** 在滑条旁边按下的，告诉系统时往左挪一点，滑条就不会抢；上下滚动和点击不受影响。 */
        private boolean away(MotionEvent e, java.util.function.Predicate<MotionEvent> next) {
            if (!besideBar) return next.test(e);
            MotionEvent m = MotionEvent.obtain(e);
            m.offsetLocation(-bar * 4, 0);
            boolean r = next.test(m);
            m.recycle();
            return r;
        }
    }

    private static final class FileHolder {
        TextView check, name, meta;
        ImageView icon, more;
        View line;
        Entry entry;
        String thumbKey;
        boolean marked;
    }

    static boolean isImageExt(String e) {
        switch (e) {
            case "jpg": case "jpeg": case "png": case "webp": case "gif": case "bmp": case "heic": case "heif":
                return true;
            default:
                return false;
        }
    }

    static boolean isVideoExt(String e) {
        switch (e) {
            case "mp4": case "mov": case "3gp": case "mkv": case "webm": case "avi": case "m4v":
                return true;
            default:
                return false;
        }
    }

    /** 图片、视频显示缩略图（后台生成、有缓存），其他显示文件图标。 */
    private void bindIcon(FileHolder h, Entry e) {
        boolean media = !e.dir && (isImageExt(e.ext) || isVideoExt(e.ext));
        String key = media ? e.f.getAbsolutePath() + "|" + e.time + "|" + e.size : null;
        if (h.thumbKey != null && !h.thumbKey.equals(key)) thumbWanted.remove(h.thumbKey);
        h.thumbKey = key;
        Bitmap b = key == null ? null : thumbs.get(key);
        if (b != null) {
            showThumb(h.icon, b);
            return;
        }
        h.icon.setImageDrawable(e.dir ? FileIcon.folder() : FileIcon.forName(e.name));
        h.icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        h.icon.setBackground(null);
        h.icon.setClipToOutline(false);
        if (key == null || thumbFailed.contains(key)) return;
        thumbWanted.put(key, Boolean.TRUE);
        if (!thumbPending.add(key)) return;
        final File f = e.f;
        final boolean video = isVideoExt(e.ext);
        final int size = px(80);
        thumbExec.execute(() -> {
            boolean wanted = thumbWanted.containsKey(key);   // 已经滑过去的就不做了，省电
            Bitmap bm = wanted ? makeThumb(f, video, size) : null;
            ui.post(() -> {
                thumbPending.remove(key);
                if (!wanted) return;
                if (bm == null) {
                    thumbFailed.add(key);
                    return;
                }
                thumbs.put(key, bm);
                if (key.equals(h.thumbKey)) showThumb(h.icon, bm);
            });
        });
    }

    private void showThumb(ImageView v, Bitmap b) {
        v.setImageBitmap(b);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setBackground(round(fg(0x22), 8, 0));
        v.setClipToOutline(true);
    }

    @SuppressWarnings("deprecation")
    private static Bitmap makeThumb(File f, boolean video, int size) {
        try {
            Bitmap b;
            if (Build.VERSION.SDK_INT >= 29) {
                Size s = new Size(size, size);
                b = video ? ThumbnailUtils.createVideoThumbnail(f, s, null) : ThumbnailUtils.createImageThumbnail(f, s, null);
            } else if (video) {
                b = ThumbnailUtils.createVideoThumbnail(f.getAbsolutePath(), MediaStore.Images.Thumbnails.MINI_KIND);
            } else {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                if (o.outWidth <= 0 || o.outHeight <= 0) return null;
                int ss = 1;
                while (o.outWidth / (ss * 2) >= size && o.outHeight / (ss * 2) >= size) ss *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = ss;
                b = BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
            }
            if (b == null) return null;
            int m = Math.min(b.getWidth(), b.getHeight());
            if (m > size * 3 / 2) {   // 缩小一点再放进缓存，省内存
                float k = size / (float) m;
                Bitmap sm = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
                if (sm != b) b.recycle();
                b = sm;
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private View makeFileRow() {
        LinearLayout outer = vertical();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(12), px(9), px(4), px(9));
        row.setMinimumHeight(px(62));
        FileHolder h = new FileHolder();
        h.check = text("", 13, ON_ACCENT);
        h.check.setGravity(Gravity.CENTER);
        h.check.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(px(22), px(22));
        clp.rightMargin = px(10);
        row.addView(h.check, clp);
        h.icon = new ImageView(this);
        row.addView(h.icon, new LinearLayout.LayoutParams(px(40), px(40)));
        LinearLayout mid = vertical();
        h.name = text("", 15.5f, INK);
        h.name.setSingleLine(true);
        h.name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        h.meta = text("", 12, MUTED);
        h.meta.setSingleLine(true);
        mid.addView(h.name);
        mid.addView(h.meta, margins(-1, -2, 0, 2, 0, 0));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, -2, 1);
        mlp.leftMargin = px(12);
        row.addView(mid, mlp);
        h.more = icon(R.drawable.ic_more, MUTED, 20);
        h.more.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        h.more.setPadding(px(12), px(12), px(12), px(12));
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(Color.TRANSPARENT);
        h.more.setBackground(ripple(oval, fg(0x22)));
        h.more.setClickable(true);
        h.more.setFocusable(false);
        h.more.setOnClickListener(v -> {
            if (h.entry != null) entryMenu(v, h.entry);
        });
        row.addView(h.more, new LinearLayout.LayoutParams(px(44), px(44)));
        outer.addView(row);
        h.line = new View(this);
        h.line.setBackgroundColor(LINE);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-1, Math.max(1, px(0.6f)));
        llp.leftMargin = px(64);
        outer.addView(h.line, llp);
        outer.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), fg(0x14)));
        outer.setTag(h);
        return outer;
    }

    // ================= ⋮ 菜单和 ＋ 菜单 =================

    static final class Item {
        final String label;
        final int icon;
        final Runnable action;
        boolean danger, gap, enabled = true;

        Item(String label, int icon, Runnable action) {
            this.label = label;
            this.icon = icon;
            this.action = action;
        }
    }

    private void entryMenu(View anchor, Entry e) {
        List<File> one = Collections.singletonList(e.f);
        List<Item> m = new ArrayList<>();
        if (!e.dir && Archives.isArchiveName(e.name)) {
            m.add(new Item(L.t("解压"), R.drawable.ic_unzip, () -> loadArchive(e.f, e.name, false)));
        }
        m.add(new Item(L.t("压缩"), R.drawable.ic_compress, () -> compressDialog(one)));
        m.add(new Item(L.t("重命名"), R.drawable.ic_rename, () -> renameDialog(e.f)));
        m.add(new Item(L.t("复制"), R.drawable.ic_copy, () -> setClip(one, false)));
        m.add(new Item(L.t("剪切"), R.drawable.ic_cut, () -> setClip(one, true)));
        m.add(new Item(L.t("属性"), R.drawable.ic_info, () -> showProps(e.f)));
        m.add(new Item(L.t("分享"), R.drawable.ic_share, () -> share(one)));
        Item del = new Item(L.t("删除"), R.drawable.ic_trash, () -> confirmDelete(one, this::refreshFiles));
        del.danger = true;
        del.gap = true;
        m.add(del);
        showMenu(anchor, e.name, m);
    }

    private ViewGroup decor() {
        return (ViewGroup) getWindow().getDecorView();
    }

    private FrameLayout newLayer(int dim) {
        closeMenuNow();
        FrameLayout layer = new FrameLayout(this);
        layer.setBackgroundColor(dim);
        layer.setClickable(true);
        layer.setOnClickListener(v -> closeMenu());
        layer.setAlpha(0f);
        decor().addView(layer, new FrameLayout.LayoutParams(-1, -1));
        layer.animate().alpha(1f).setDuration(160).start();
        menuLayer = layer;
        return layer;
    }

    /** 苹果风格的弹出菜单：文字在左、图标在右，从按钮处弹出。 */
    private void showMenu(View anchor, String title, List<Item> items) {
        FrameLayout layer = newLayer(0x66000000);
        LinearLayout card = vertical();
        card.setBackground(round(MENU, 14, fg(0x1F)));
        card.setElevation(px(18));
        card.setClipToOutline(true);
        card.setClickable(true);
        if (title != null) {
            TextView t = text(title, 12, MUTED);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            t.setGravity(Gravity.CENTER);
            t.setPadding(px(16), px(10), px(16), px(10));
            card.addView(t);
            card.addView(divider(0));
        }
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (i > 0) {
                if (it.gap) {
                    View g = new View(this);
                    g.setBackgroundColor(0x40000000);
                    card.addView(g, new LinearLayout.LayoutParams(-1, px(7)));
                } else {
                    card.addView(divider(0));
                }
            }
            card.addView(menuRow(it));
        }
        int w = px(236);
        card.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = card.getMeasuredHeight();
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        int dw = decor().getWidth(), dh = decor().getHeight();
        int x = Math.max(px(12), Math.min(dw - w - px(12), loc[0] + anchor.getWidth() - w));
        int below = loc[1] + anchor.getHeight();
        boolean down = below + h + px(40) < dh;
        int y = down ? below : Math.max(px(40), loc[1] - h);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, -2, Gravity.TOP | Gravity.START);
        lp.leftMargin = x;
        lp.topMargin = y;
        layer.addView(card, lp);
        card.setPivotX(w - px(20));
        card.setPivotY(down ? 0 : h);
        card.setScaleX(0.6f);
        card.setScaleY(0.6f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(240)
                .setInterpolator(new OvershootInterpolator(0.9f)).start();
    }

    private View menuRow(Item it) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(16), 0, px(14), 0);
        r.setMinimumHeight(px(46));
        r.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), fg(0x1F)));
        int color = it.danger ? RED : INK;
        TextView t = text(it.label, 16, color);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(icon(it.icon, color, 20));
        r.setClickable(it.enabled);
        r.setAlpha(it.enabled ? 1f : 0.35f);
        r.setOnClickListener(v -> {
            closeMenuNow();
            it.action.run();
        });
        return r;
    }

    private View fab() {
        ImageView f = icon(R.drawable.ic_plus, ON_ACCENT, 26);
        f.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(ACCENT);
        f.setBackground(ripple(oval, fg(0x33)));
        f.setElevation(px(8));
        f.setClickable(true);
        f.setContentDescription(L.t("新建"));
        f.setOnClickListener(this::openFabMenu);
        return f;
    }

    /** ＋ 展开：粘贴、文件夹、文件、相机、相册。 */
    private void openFabMenu(View fab) {
        FrameLayout layer = newLayer(0x8C000000);
        int[] loc = new int[2];
        fab.getLocationInWindow(loc);
        int dw = decor().getWidth(), dh = decor().getHeight();

        List<Item> items = new ArrayList<>();
        Item paste = new Item(clip.isEmpty() ? L.t("粘贴") : L.t("粘贴（") + clip.size() + L.t(" 项）"), R.drawable.ic_paste, this::paste);
        paste.enabled = !clip.isEmpty();
        items.add(paste);
        items.add(new Item(L.t("文件夹"), R.drawable.ic_folder_add, this::newFolderDialog));
        items.add(new Item(L.t("文件"), R.drawable.ic_file_add, this::importFiles));
        items.add(new Item(L.t("相机"), R.drawable.ic_camera, this::takePhoto));
        items.add(new Item(L.t("相册"), R.drawable.ic_image, this::importPhotos));

        LinearLayout colm = vertical();
        colm.setGravity(Gravity.END);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            TextView label = text(it.label, 15, INK);
            label.setPadding(px(14), px(8), px(14), px(8));
            label.setBackground(round(MENU, 12, fg(0x1F)));
            label.setElevation(px(4));
            r.addView(label);
            ImageView ic = icon(it.icon, INK, 22);
            ic.setScaleType(ImageView.ScaleType.CENTER);
            GradientDrawable o = new GradientDrawable();
            o.setShape(GradientDrawable.OVAL);
            o.setColor(DARK ? 0xFF3A3936 : 0xFFFFFFFF);
            o.setStroke(Math.max(1, px(0.8f)), fg(0x24));
            ic.setBackground(o);
            ic.setElevation(px(4));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(px(48), px(48));
            ilp.leftMargin = px(12);
            ilp.rightMargin = px(4);
            r.addView(ic, ilp);
            r.setAlpha(it.enabled ? 1f : 0.4f);
            if (it.enabled) {
                r.setClickable(true);
                r.setOnClickListener(v -> {
                    closeMenuNow();
                    it.action.run();
                });
            } else {
                r.setClickable(true);
                r.setOnClickListener(v -> toast(L.t("先在 ⋮ 菜单里点「复制」或「剪切」")));
            }
            colm.addView(r, margins(-2, -2, 0, 0, 0, 12));
            // 依次弹出
            r.setTranslationY(px(24));
            r.setScaleX(0.8f);
            r.setScaleY(0.8f);
            r.setPivotX(px(200));
            r.animate().translationY(0).scaleX(1f).scaleY(1f).setStartDelay(30L * (items.size() - 1 - i))
                    .setDuration(260).setInterpolator(new OvershootInterpolator(1.2f)).start();
        }
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        clp.rightMargin = dw - (loc[0] + fab.getWidth());
        clp.bottomMargin = dh - loc[1] + px(8);
        layer.addView(colm, clp);

        // 同一个位置放一个 × 按钮（+ 转 45°）
        ImageView close = icon(R.drawable.ic_plus, ON_ACCENT, 26);
        close.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(ACCENT);
        close.setBackground(oval);
        close.setElevation(px(8));
        close.setClickable(true);
        close.setOnClickListener(v -> closeMenu());
        FrameLayout.LayoutParams xlp = new FrameLayout.LayoutParams(fab.getWidth(), fab.getHeight(), Gravity.TOP | Gravity.START);
        xlp.leftMargin = loc[0];
        xlp.topMargin = loc[1];
        layer.addView(close, xlp);
        close.animate().rotation(45f).setDuration(220).setInterpolator(new OvershootInterpolator(1.5f)).start();
    }

    private void closeMenu() {
        FrameLayout l = menuLayer;
        if (l == null) return;
        menuLayer = null;
        l.setClickable(false);
        l.animate().alpha(0f).setDuration(130).withEndAction(() -> decor().removeView(l)).start();
    }

    private void closeMenuNow() {
        if (menuLayer != null) decor().removeView(menuLayer);
        menuLayer = null;
    }

    // ================= 文件操作 =================

    interface Op {
        void run(Archives.Progress p) throws Exception;
    }

    /** 在后台做一件事，显示进度，可以取消。 */
    private void runOp(String title, String verb, String failTitle, Op op, Runnable done) {
        cancel = false;
        opTotal = -1;
        showWorking(title, true);
        ovVerb = verb;
        exec.execute(() -> {
            final long[] doneB = {0};
            final int[] count = {0};
            final String[] cur = {""};
            final long[] last = {0};
            Archives.Progress p = new Archives.Progress() {
                @Override
                public boolean cancelled() {
                    return cancel;
                }

                @Override
                public void onFile(String n) {
                    cur[0] = n;
                    count[0]++;
                    tick();
                }

                @Override
                public void onBytes(long n) {
                    doneB[0] += n;
                    tick();
                }

                private void tick() {
                    long now = SystemClock.uptimeMillis();
                    if (now - last[0] < 80) return;
                    last[0] = now;
                    final long d = doneB[0];
                    final int c = count[0];
                    final String s = cur[0];
                    final long tot = opTotal;
                    ui.post(() -> updateWorking(d, tot, c, s));
                }
            };
            try {
                op.run(p);
                ui.post(() -> {
                    hideWorking();
                    done.run();
                });
            } catch (Throwable t) {
                boolean c = Archives.findCancel(t) != null;
                ui.post(() -> {
                    hideWorking();
                    if (c) toast(L.t("已取消"));
                    else alert(failTitle, describeOp(t));
                    refreshFiles();
                });
            }
        });
    }

    private void setClip(List<File> files, boolean cut) {
        clip.clear();
        clip.addAll(files);
        clipCut = cut;
        if (selecting) exitSelecting();
        toast((cut ? L.t("已剪切 ") : L.t("已复制 ")) + files.size() + L.t(" 项，到要放的文件夹点 ＋ → 粘贴"));
    }

    private void paste() {
        clip.removeIf(f -> !f.exists());
        if (clip.isEmpty()) {
            toast(L.t("要粘贴的文件已经不在了"));
            return;
        }
        final File dst = fmDir;
        final List<File> src = new ArrayList<>(clip);
        final boolean cut = clipCut;
        for (File f : src) {
            if (f.isDirectory() && FileOps.isInside(dst, f)) {
                alert(L.t("不能这样粘贴"), L.t("不能把文件夹「") + f.getName() + L.t("」放进它自己里面。"));
                return;
            }
        }
        runOp(cut ? L.t("正在移动…") : L.t("正在复制…"), L.t("已处理"), cut ? L.t("移动失败") : L.t("复制失败"), p -> {
            long t = 0;
            for (File f : src) t += FileOps.measure(f)[0];
            opTotal = t;
            for (File f : src) {
                File parent = f.getParentFile();
                if (cut && parent != null && FileOps.isInside(parent, dst) && FileOps.isInside(dst, parent)) continue;  // 原地剪切粘贴：不用动
                File r = cut ? FileOps.move(f, dst, p) : FileOps.copy(f, dst, p);
                scan(r);
            }
        }, () -> {
            if (cut) clip.clear();
            toast(cut ? L.t("移动好了") : L.t("复制好了"));
            refreshFiles();
        });
    }

    private void compressDialog(List<File> src) {
        if (src.isEmpty()) return;
        File first = src.get(0);
        File dir = first.getParentFile() != null ? first.getParentFile() : fmDir;
        String base = src.size() == 1 ? (first.isDirectory() ? first.getName() : Archives.baseName(first.getName()))
                : (dir.equals(fmRoot) ? fmRootName : dir.getName());
        LinearLayout box = vertical();
        box.setPadding(px(22), px(6), px(22), 0);
        EditText name = field(L.t("压缩包名字"), false);
        name.setText(base + ".zip");
        name.setSelection(0, base.length());
        EditText pw = field(L.t("密码（不填就不加密）"), true);
        TextView note = text("", 12, MUTED);
        note.setLineSpacing(px(2), 1f);
        final boolean[] seven = {false};
        FrameLayout segBox = new FrameLayout(this);
        Runnable[] fmt = new Runnable[1];
        fmt[0] = () -> {
            segBox.removeAllViews();
            segBox.addView(segmented(new String[]{"zip", "7z"}, seven[0] ? 1 : 0, i -> {
                if (seven[0] == (i == 1)) return;
                seven[0] = i == 1;
                String cur = name.getText().toString();
                String low = cur.toLowerCase(Locale.ROOT);
                if (seven[0] && low.endsWith(".zip")) name.setText(cur.substring(0, cur.length() - 4) + ".7z");
                else if (!seven[0] && low.endsWith(".7z")) name.setText(cur.substring(0, cur.length() - 3) + ".zip");
                fmt[0].run();
            }, 13), new FrameLayout.LayoutParams(-1, px(34)));
            pw.setVisibility(seven[0] ? View.GONE : View.VISIBLE);
            note.setText(seven[0]
                    ? L.t("7z 压得更小，但压缩要慢一些。电脑上用 7-Zip、WinRAR 都能打开。7z 暂时不能设密码，要加密请选 zip。")
                    : L.t("会压缩成 zip，电脑和手机都能打开。设了密码就用 AES-256 加密，WinRAR、7-Zip 都能解。"));
        };
        fmt[0].run();
        box.addView(segBox, margins(-1, -2, 0, 4, 0, 10));
        box.addView(name);
        box.addView(pw, margins(-1, -2, 0, 6, 0, 0));
        box.addView(note, margins(-1, -2, 4, 8, 4, 0));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(src.size() == 1 ? L.t("压缩「") + first.getName() + L.t("」") : L.t("压缩 ") + src.size() + L.t(" 项"))
                .setView(box)
                .setPositiveButton(L.t("压缩"), (di, w) -> {
                    String n = Archives.cleanName(name.getText().toString().trim());
                    if (n.isEmpty() || n.equals("_")) n = base;
                    final boolean as7z = seven[0];
                    String ext = as7z ? ".7z" : ".zip";
                    if (!n.toLowerCase(Locale.ROOT).endsWith(ext)) n += ext;
                    final File out = FileOps.unique(dir, n);
                    final char[] pass = !as7z && pw.getText().length() > 0 ? pw.getText().toString().toCharArray() : null;
                    runOp(L.t("正在压缩…"), L.t("已压缩"), L.t("压缩失败"), p -> {
                        long t = 0;
                        for (File f : src) t += FileOps.measure(f)[0];
                        opTotal = t;
                        if (as7z) FileOps.sevenZ(src, out, p);
                        else FileOps.zip(src, out, pass, p);
                        scan(out);
                    }, () -> {
                        toast(L.t("压缩好了：") + out.getName());
                        if (selecting) exitSelecting();
                        else refreshFiles();
                    });
                })
                .setNegativeButton(L.t("取消"), null)
                .create();
        showWithKeyboard(d, name);
    }

    private void renameDialog(File f) {
        EditText et = field(L.t("新名字"), false);
        String n = f.getName();
        String fixed = f.isDirectory() ? n : Archives.realName(n);   // xxx.apk.1 直接帮忙填好 xxx.apk
        et.setText(fixed);
        int dot = f.isDirectory() ? -1 : fixed.lastIndexOf('.');
        et.setSelection(0, dot > 0 ? dot : fixed.length());
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(px(22), px(8), px(22), 0);
        wrap.addView(et);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(L.t("重命名"))
                .setView(wrap)
                .setPositiveButton(L.t("好"), (di, w) -> {
                    String nn = et.getText().toString().trim();
                    if (nn.isEmpty() || nn.equals(n)) return;
                    if (nn.contains("/") || nn.equals(".") || nn.equals("..")) {
                        toast(L.t("名字里不能有 /"));
                        return;
                    }
                    File dst = new File(f.getParentFile(), nn);
                    if (dst.exists()) {
                        toast(L.t("这里已经有叫「") + nn + L.t("」的了"));
                        return;
                    }
                    if (f.renameTo(dst)) {
                        if (clip.remove(f)) clip.add(dst);
                        scan(dst);
                        refreshFiles();
                    } else {
                        toast(hasAllFiles() ? L.t("改名失败") : L.t("改名失败，可能需要开启所有文件访问权限"));
                    }
                })
                .setNegativeButton(L.t("取消"), null)
                .create();
        showWithKeyboard(d, et);
    }

    private void newFolderDialog() {
        EditText et = field(L.t("文件夹名字"), false);
        String def = FileOps.unique(fmDir, L.t("新建文件夹")).getName();
        et.setText(def);
        et.selectAll();
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(px(22), px(8), px(22), 0);
        wrap.addView(et);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(L.t("新建文件夹"))
                .setView(wrap)
                .setPositiveButton(L.t("新建"), (di, w) -> {
                    String nn = Archives.cleanName(et.getText().toString().trim());
                    if (nn.isEmpty() || nn.equals("_")) nn = def;
                    File dst = new File(fmDir, nn);
                    if (dst.exists()) {
                        toast(L.t("这里已经有叫「") + nn + L.t("」的了"));
                    } else if (!dst.mkdirs()) {
                        toast(hasAllFiles() ? L.t("建不了文件夹") : L.t("建不了文件夹，可能需要开启所有文件访问权限"));
                    }
                    refreshFiles();
                })
                .setNegativeButton(L.t("取消"), null)
                .create();
        showWithKeyboard(d, et);
    }

    /** 从手机里挑文件，复制到当前文件夹。 */
    private void importFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (ActivityNotFoundException e) {
            toast(L.t("手机上找不到文件选择器"));
        }
    }

    /** 从相册挑照片/视频，复制到当前文件夹。 */
    private void importPhotos() {
        Intent i;
        if (Build.VERSION.SDK_INT >= 33) {
            i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, Math.min(100, MediaStore.getPickImagesMaxLimit()));
        } else {
            i = new Intent(Intent.ACTION_GET_CONTENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (ActivityNotFoundException e) {
            toast(L.t("手机上找不到相册"));
        }
    }

    private void importUris(List<Uri> uris) {
        final File dst = fmDir;
        runOp(L.t("正在导入…"), L.t("已导入"), L.t("导入失败"), p -> {
            for (Uri u : uris) {
                if (p.cancelled()) throw new Archives.CancelledException();
                File out = FileOps.unique(dst, queryName(u));
                p.onFile(out.getName());
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IOException(L.t("读不到文件"));
                    Archives.writeTo(in, out, p);
                } catch (Exception e) {
                    out.delete();
                    throw e;
                }
                scan(out);
            }
        }, () -> {
            toast(L.t("导入了 ") + uris.size() + L.t(" 个文件"));
            refreshFiles();
        });
    }

    /** 用系统相机拍照，照片直接存进当前文件夹（不需要相机权限）。 */
    private void takePhoto() {
        String n = "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date()) + ".jpg";
        File f = FileOps.unique(fmDir, n);
        try {
            Uri u = uriFor(f);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, u);
            i.setClipData(ClipData.newRawUri("", u));
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            cameraFile = f;
            startActivityForResult(i, REQ_CAMERA);
        } catch (ActivityNotFoundException e) {
            cameraFile = null;
            toast(L.t("手机上找不到相机"));
        } catch (Exception e) {
            cameraFile = null;
            toast(L.t("打不开相机：") + e.getMessage());
        }
    }

    private void showProps(File f) {
        showWorking(L.t("正在计算…"), false);
        exec.execute(() -> {
            long[] m = FileOps.measure(f);
            ui.post(() -> {
                hideWorking();
                StringBuilder s = new StringBuilder();
                s.append(L.t("类型：")).append(typeOf(f)).append('\n');
                s.append(L.t("位置：")).append(displayPath(f.getParentFile() != null ? f.getParentFile() : f)).append('\n');
                s.append(L.t("大小：")).append(fmtSize(m[0]));
                if (m[0] >= 1024) s.append(L.t("（")).append(String.format(Locale.ROOT, "%,d", m[0])).append(L.t(" 字节）"));
                s.append('\n');
                if (f.isDirectory()) s.append(L.t("包含：")).append(m[1]).append(L.t(" 个文件，")).append(m[2]).append(L.t(" 个文件夹\n"));
                s.append(L.t("修改时间：")).append(new SimpleDateFormat(L.t("yyyy年M月d日 HH:mm"), L.locale()).format(new Date(f.lastModified())));
                alert(f.getName(), s.toString());
            });
        });
    }

    private static String typeOf(File f) {
        if (f.isDirectory()) return L.t("文件夹");
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        if (dot <= 0) return L.t("文件");
        String e = n.substring(dot + 1).toUpperCase(Locale.ROOT);
        return Archives.isArchiveName(n) ? L.t("压缩包（") + e + L.t("）") : e + L.t(" 文件");
    }

    private void share(List<File> files) {
        for (File f : files) {
            if (f.isDirectory()) {
                toast(L.t("文件夹不能直接分享，可以先压缩再分享"));
                return;
            }
        }
        if (files.size() == 1) {
            shareFile(files.get(0));
            return;
        }
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (File f : files) uris.add(uriFor(f));
            Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.setType("*/*");
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, L.t("分享到")));
        } catch (Exception e) {
            toast(L.t("分享失败：") + e.getMessage());
        }
    }

    /** 删除：先放进「最近删除」，30 天内能恢复。 */
    private void confirmDelete(List<File> files, Runnable after) {
        if (files.isEmpty()) return;
        String what = files.size() == 1 ? L.t("「") + files.get(0).getName() + L.t("」") : files.size() + L.t(" 项");
        boolean hard = false;
        for (File f : files) if (trash.cannotHold(f)) hard = true;
        final boolean permanent = hard;
        new AlertDialog.Builder(this)
                .setTitle(L.f("删除%s？", what))
                .setMessage(permanent
                        ? L.t("里面包含「最近删除」本身，所以会直接彻底删除，找不回来。")
                        : L.t("会先放进「最近删除」，30 天内可以恢复。\n（在「位置」页最下面）"))
                .setPositiveButton(permanent ? L.t("彻底删除") : L.t("删除"), (d, w) -> moveToTrash(files, permanent, after))
                .setNegativeButton(L.t("取消"), null)
                .show();
    }

    /** 放进「最近删除」（permanent 时直接删）。 */
    private void moveToTrash(List<File> files, boolean permanent, Runnable after) {
                    showWorking(L.t("正在删除…"), false);
                    exec.execute(() -> {
                        List<String> gone = new ArrayList<>();
                        for (File f : files) collect(f, gone, 0);
                        long now = System.currentTimeMillis();
                        for (File f : files) {
                            try {
                                if (trash.cannotHold(f)) FileOps.deleteRecursive(f);
                                else trash.put(f, now, NOOP);
                            } catch (Exception ignored) {
                            }
                        }
                        // 让相册等 App 也知道这些文件不在了
                        if (!gone.isEmpty()) MediaScannerConnection.scanFile(getApplicationContext(), gone.toArray(new String[0]), null, null);
                        ui.post(() -> {
                            hideWorking();
                            clip.removeIf(f -> !f.exists());
                            boolean left = false;
                            for (File f : files) if (f.exists()) left = true;
                            if (left) toast(L.t("有些没删掉（可能没有权限）"));
                            else if (!permanent) toast(L.t("已移到「最近删除」"));
                            after.run();
                        });
                    });
    }

    // ================= 页面：社交文件（微信 / QQ） =================

    private void showSocial() {
        screen = Screen.SOCIAL;
        closeMenuNow();
        boolean cloud = socialGroup == Social.Group.CLOUD;
        LinearLayout col = vertical();
        LinearLayout bar = (LinearLayout) topBar(cloud ? L.t("网盘下载") : L.t("社交文件"),
                cloud ? L.t("网盘 App 下载到手机里的文件") : L.t("聊天 App 存到手机里的文件"));
        col.addView(bar);
        if (!hasAllFiles()) {
            col.addView(permissionCard(), margins(-1, -2, 16, 8, 16, 0));
            setScreen(col);
            return;
        }
        if (socialApps == null) socialApps = Social.present(Environment.getExternalStorageDirectory(), socialGroup);
        if (socialApps.isEmpty()) {
            ScrollView sv = new ScrollView(this);
            LinearLayout empty = vertical();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(px(22), px(30), px(22), px(30));
            empty.addView(icon(cloud ? R.drawable.ic_cloud : R.drawable.ic_chat, ink(0x55), 52));
            TextView et = text(cloud ? L.t("还没找到网盘下载的文件") : L.t("还没找到聊天 App 存的文件"), 16, INK);
            et.setGravity(Gravity.CENTER);
            empty.addView(et, margins(-2, -2, 0, 12, 0, 0));
            TextView help = text((cloud ? L.t("启封不联网，没法直接登录网盘。先在网盘 App 里把文件下载到手机，下载好的就会出现在这里，可以直接解压。")
                    : L.t("在聊天 App 里把文件「保存到手机」或「下载」后，就会出现在这里。"))
                    + "\n\n" + L.t("能认出的 App：") + TextUtils.join(L.t("、"),
                    Social.names(socialGroup).stream().map(L::t).collect(java.util.stream.Collectors.toList())), 13, MUTED);
            help.setLineSpacing(px(3), 1f);
            help.setPadding(px(16), px(14), px(16), px(14));
            help.setBackground(glass(14));
            empty.addView(help, margins(-1, -2, 0, 18, 0, 0));
            TextView add = button(L.t("手动添加文件夹"), false);
            add.setOnClickListener(v -> addCustomFolder());
            empty.addView(add, margins(-1, px(48), 0, 14, 0, 0));
            TextView addNote = text(L.t("没认出来的 App，可以自己选它存文件的文件夹。"), 12, MUTED);
            addNote.setGravity(Gravity.CENTER);
            empty.addView(addNote, margins(-1, -2, 0, 8, 0, 0));
            sv.addView(empty);
            col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
            setScreen(col);
            return;
        }
        if (!socialApps.contains(socialApp)) socialApp = socialApps.get(0);
        final Social.App app = socialApp;
        final boolean mine = Social.isMine(app);
        Social.Result data = socialData.get(app);
        if (mine && !picking) bar.addView(navText(L.t("管理"), false, v -> manageCustomFolders()));
        if (data != null && !data.files.isEmpty()) {
            if (picking) {
                bar.addView(navText(L.t("全选"), false, v -> pickAll(this::showSocial)));
                bar.addView(navText(L.t("完成"), true, v -> stopPicking()));
            } else {
                bar.addView(navText(L.t("选择"), false, v -> startPicking(this::showSocial)));
                bar.addView(navText(L.t("清理"), false, v -> socialCleanDialog()));
            }
        }

        LinearLayout in = vertical();
        in.setPadding(px(16), 0, px(16), 0);
        col.addView(in, new LinearLayout.LayoutParams(-1, 0, 1));

        // App：多了就横着滑
        android.widget.HorizontalScrollView appScroll = new android.widget.HorizontalScrollView(this);
        appScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout appRow = new LinearLayout(this);
        View sel = null;
        for (Social.App a : socialApps) {
            boolean on = a == app;
            TextView chip = text(L.t(a.label), 14.5f, on ? ON_ACCENT : INK);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(px(16), 0, px(16), 0);
            chip.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            chip.setBackground(ripple(round(on ? ACCENT : fg(0x1A), 18, on ? 0 : fg(0x14)), fg(0x22)));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (socialApp == a) return;
                socialApp = a;
                socialCat = Social.Cat.ALL;
                picking = false;
                picked.clear();
                showSocial();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(36));
            lp.rightMargin = px(8);
            appRow.addView(chip, lp);
            if (on) sel = chip;
        }
        TextView plus = text("＋ " + L.t("添加"), 14.5f, ACCENT);
        plus.setGravity(Gravity.CENTER);
        plus.setPadding(px(14), 0, px(14), 0);
        plus.setBackground(ripple(round(0, 18, 0x33D97757), fg(0x22)));
        plus.setClickable(true);
        plus.setOnClickListener(v -> addCustomFolder());
        appRow.addView(plus, new LinearLayout.LayoutParams(-2, px(36)));
        appScroll.addView(appRow);
        in.addView(appScroll, margins(-1, -2, 0, 4, 0, 10));
        final View selChip = sel;
        if (selChip != null) appScroll.post(() -> appScroll.scrollTo(Math.max(0, selChip.getLeft() - px(40)), 0));

        // 重新扫描（每次进来扫一次；有旧结果先显示旧的）
        if (!socialFresh.contains(app)) {
            socialFresh.add(app);
            final int gen = ++socialGen;
            final File storage = Environment.getExternalStorageDirectory();
            listExec.execute(() -> {
                Social.Result r = Social.scan(storage, app, () -> gen != socialGen);
                ui.post(() -> {
                    if (gen != socialGen) return;
                    Social.Result old = socialData.get(app);
                    socialData.put(app, r);
                    if (screen == Screen.SOCIAL && socialApp == app && !sameFiles(old, r)) showSocial();
                });
            });
        }

        if (data == null) {
            LinearLayout wait = vertical();
            wait.setGravity(Gravity.CENTER);
            ProgressBar pb = new ProgressBar(this);
            pb.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
            wait.addView(pb, new LinearLayout.LayoutParams(px(34), px(34)));
            wait.addView(text(mine ? L.t("正在查找文件…") : L.t("正在查找") + L.t(app.label) + L.t("的文件…"), 13, MUTED), margins(-2, -2, 0, 10, 0, 0));
            in.addView(wait, new LinearLayout.LayoutParams(-1, 0, 1));
            setScreen(col);
            return;
        }

        if (data.scanned.isEmpty() || data.files.isEmpty()) {
            ScrollView sv = new ScrollView(this);
            LinearLayout empty = vertical();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(px(6), px(30), px(6), px(30));
            empty.addView(icon(R.drawable.ic_chat, ink(0x55), 52));
            TextView et = text(mine ? (data.scanned.isEmpty() ? L.t("添加的文件夹不见了") : L.t("添加的文件夹里没有文件"))
                    : data.scanned.isEmpty() ? L.t("没找到") + L.t(app.label) + L.t("存到手机的文件") : L.t(app.label) + L.t("的文件夹里是空的"), 16, INK);
            et.setGravity(Gravity.CENTER);
            empty.addView(et, margins(-2, -2, 0, 12, 0, 0));
            TextView help = text(socialHelp(app), 13, MUTED);
            help.setLineSpacing(px(3), 1f);
            help.setPadding(px(16), px(14), px(16), px(14));
            help.setBackground(glass(14));
            empty.addView(help, margins(-1, -2, 0, 18, 0, 0));
            sv.addView(empty);
            in.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
            setScreen(col);
            return;
        }

        // 总数
        String sum = L.t("共 ") + data.files.size() + L.t(" 个文件 · ") + fmtSize(Social.bytes(data.files));
        if (data.truncated) sum += L.t("（太多了，只显示前 ") + Social.MAX_FILES + L.t(" 个）");
        in.addView(text(sum, 12.5f, MUTED), margins(-1, -2, 2, 0, 0, 8));

        // 分类
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        for (Social.Cat c : Social.Cat.values()) {
            int n = Social.count(data.files, c);
            if (n == 0 && c != Social.Cat.ALL && c != socialCat) continue;
            boolean on = c == socialCat;
            TextView chip = text(L.t(c.label) + " " + n, 13.5f, on ? ON_ACCENT : INK);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(px(14), 0, px(14), 0);
            chip.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            chip.setBackground(ripple(round(on ? ACCENT : fg(0x1A), 16, on ? 0 : fg(0x14)), fg(0x22)));
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                socialCat = c;
                picking = false;
                picked.clear();
                showSocial();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(32));
            lp.rightMargin = px(8);
            chips.addView(chip, lp);
        }
        hs.addView(chips);
        in.addView(hs, margins(-1, -2, 0, 0, 0, 10));

        in.addView(segmented(SOCIAL_SORTS, socialSort, i -> {
            socialSort = i;
            showSocial();
        }, 13), margins(-1, px(32), 0, 0, 0, 10));

        // 列表
        List<Social.Found> shown = new ArrayList<>();
        for (Social.Found x : data.files) if (socialCat == Social.Cat.ALL || x.cat == socialCat) shown.add(x);
        Collator coll = Collator.getInstance(Locale.CHINA);
        if (socialSort == 1) shown.sort((a, b) -> Long.compare(b.size, a.size));
        else if (socialSort == 2) shown.sort((a, b) -> coll.compare(a.name, b.name));
        else shown.sort((a, b) -> Long.compare(b.time, a.time));
        List<Entry> entries = new ArrayList<>(shown.size());
        for (Social.Found x : shown) entries.add(new Entry(x.f, false, x.size, x.time));

        ListView lv = pickList(entries, i -> {
            Social.Found x = shown.get(i);
            return fmtSize(x.size) + " · " + fmtDate(x.time) + " · " + L.t(x.source);
        }, i -> socialOpen(shown.get(i)), (m, i) -> socialMenu(m, shown.get(i)), this::showSocial);
        FrameLayout box = new FrameLayout(this);
        box.addView(lv, new FrameLayout.LayoutParams(-1, -2));
        in.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));

        if (picking) {
            in.addView(pickBottom(this::rescanSocial), margins(-1, -2, 0, 8, 0, 12));
        } else {
            TextView foot = text(L.t("只显示存到公共位置的文件 · 来自：") + TextUtils.join(L.t("、"), data.scanned.stream().map(L::t).distinct().collect(java.util.stream.Collectors.toList())), 11.5f, MUTED);
            foot.setGravity(Gravity.CENTER);
            in.addView(foot, margins(-1, -2, 0, 8, 0, 14));
        }
        setScreen(col);
    }

    // ---------- 自己添加的文件夹 ----------

    private void loadCustomFolders() {
        for (Social.Group g : Social.Group.values()) {
            List<String> l = new ArrayList<>();
            for (String x : prefs.getString("custom_" + g.name(), "").split("\n")) {
                if (!x.isEmpty() && !l.contains(x)) l.add(x);
            }
            Social.custom.put(g, l);
        }
    }

    private void saveCustomFolders(Social.Group g) {
        List<String> l = Social.custom.get(g);
        prefs.edit().putString("custom_" + g.name(), l == null ? "" : TextUtils.join("\n", l)).apply();
    }

    private void refreshMine(Social.Group g) {
        Social.App m = Social.mine(g);
        socialApps = null;
        socialFresh.remove(m);
        socialData.remove(m);
        picking = false;
        picked.clear();
    }

    private void addCustomFolder() {
        final Social.Group g = socialGroup;
        final File storage = Environment.getExternalStorageDirectory();
        pickFolder(g == Social.Group.CLOUD ? L.t("选网盘存文件的文件夹") : L.t("选聊天 App 存文件的文件夹"), storage, dir -> {
            String rel = Social.relative(storage, dir);
            if (rel == null) {
                toast(L.t("这个文件夹读不了"));
                return;
            }
            if (rel.isEmpty()) {
                toast(L.t("请选一个具体的文件夹，不能选整个手机"));
                return;
            }
            List<String> l = Social.custom.computeIfAbsent(g, k -> new ArrayList<>());
            if (!l.contains(rel)) l.add(rel);
            saveCustomFolders(g);
            refreshMine(g);
            socialApp = Social.mine(g);
            socialCat = Social.Cat.ALL;
            showSocial();
        });
    }

    private void manageCustomFolders() {
        final Social.Group g = socialGroup;
        List<String> l = Social.custom.computeIfAbsent(g, k -> new ArrayList<>());
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = L.t("内部存储/") + l.get(i);
        boolean[] del = new boolean[names.length];
        new AlertDialog.Builder(this)
                .setTitle(L.t("我添加的文件夹"))
                .setMultiChoiceItems(names, del, (d, i, on) -> del[i] = on)
                .setPositiveButton(L.t("不再显示勾选的"), (d, w) -> {
                    for (int i = del.length - 1; i >= 0; i--) if (del[i]) l.remove(i);
                    saveCustomFolders(g);
                    refreshMine(g);
                    showSocial();
                })
                .setNeutralButton(L.t("再添加一个"), (d, w) -> addCustomFolder())
                .setNegativeButton(L.t("取消"), null)
                .show();
    }

    /** 选一个文件夹：只在手机存储里，隐藏的和读不了的（比如 Android/data）不显示。 */
    private void pickFolder(String title, File start, Consumer<File> onPick) {
        final File storage = Environment.getExternalStorageDirectory();
        final File[] cur = {start != null && start.isDirectory() && Social.relative(storage, start) != null ? start : storage};
        LinearLayout box = vertical();
        TextView path = text("", 12.5f, MUTED);
        path.setSingleLine(true);
        path.setEllipsize(TextUtils.TruncateAt.START);
        box.addView(path, margins(-1, -2, 22, 2, 22, 6));
        ScrollView sv = new ScrollView(this);
        LinearLayout list = vertical();
        sv.addView(list);
        box.addView(sv, new LinearLayout.LayoutParams(-1, px(320)));
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(L.t("选这里"), (di, w) -> onPick.accept(cur[0]))
                .setNegativeButton(L.t("取消"), null)
                .setNeutralButton(L.t("新建文件夹"), null)
                .create();
        Runnable[] load = new Runnable[1];
        load[0] = () -> {
            path.setText(displayPath(cur[0]));
            list.removeAllViews();
            if (!cur[0].equals(storage)) {
                list.addView(folderRow(R.drawable.ic_chevron_left, L.t("上一级"), () -> {
                    cur[0] = cur[0].getParentFile();
                    load[0].run();
                }));
            }
            List<File> dirs = new ArrayList<>();
            File[] ks = cur[0].listFiles();
            if (ks != null) for (File k : ks) {
                if (k.isDirectory() && !k.getName().startsWith(".") && k.canRead() && k.list() != null) dirs.add(k);
            }
            Collator coll = Collator.getInstance(L.locale());
            dirs.sort((a, b) -> coll.compare(a.getName(), b.getName()));
            int n = 0;
            for (File k : dirs) {
                if (++n > 1000) break;
                list.addView(folderRow(R.drawable.ic_folder, k.getName(), () -> {
                    cur[0] = k;
                    load[0].run();
                }));
            }
            if (dirs.isEmpty()) {
                TextView none = text(L.t("这里没有文件夹了，可以直接「选这里」"), 13, MUTED);
                none.setPadding(px(22), px(14), px(22), px(14));
                list.addView(none);
            }
            sv.scrollTo(0, 0);
        };
        load[0].run();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            EditText et = field(L.t("文件夹名字"), false);
            String def = FileOps.unique(cur[0], L.t("新建文件夹")).getName();
            et.setText(def);
            et.selectAll();
            FrameLayout wrap = new FrameLayout(this);
            wrap.setPadding(px(22), px(8), px(22), 0);
            wrap.addView(et);
            AlertDialog nd = new AlertDialog.Builder(this)
                    .setTitle(L.t("新建文件夹"))
                    .setView(wrap)
                    .setPositiveButton(L.t("新建"), (di, w) -> {
                        String nn = Archives.cleanName(et.getText().toString().trim());
                        if (nn.isEmpty() || nn.equals("_") || nn.equals(".") || nn.equals("..")) nn = def;
                        File dst = new File(cur[0], nn);
                        if (!dst.isDirectory() && !dst.mkdirs()) {
                            toast(L.t("建不了文件夹"));
                            return;
                        }
                        cur[0] = dst;
                        load[0].run();
                    })
                    .setNegativeButton(L.t("取消"), null)
                    .create();
            showWithKeyboard(nd, et);
        }));
        d.show();
    }

    private View folderRow(int iconRes, String name, Runnable click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(22), px(10), px(22), px(10));
        r.setMinimumHeight(px(46));
        r.addView(icon(iconRes, ACCENT, 22));
        TextView t = text(name, 15, INK);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        r.addView(t, margins(0, -2, 14, 0, 0, 0, 1));
        r.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), fg(0x14)));
        r.setClickable(true);
        r.setOnClickListener(v -> click.run());
        return r;
    }

    /** 从「位置」页进来：重新看看手机上有哪些 App，重新扫。 */
    private void openSocial(Social.Group g) {
        loadCustomFolders();
        if (socialGroup != g) socialCat = Social.Cat.ALL;
        socialGroup = g;
        socialApps = null;
        socialFresh.clear();
        picking = false;
        picked.clear();
        showSocial();
    }

    private static boolean sameFiles(Social.Result a, Social.Result b) {
        if (a == null || b == null || a.files.size() != b.files.size() || a.truncated != b.truncated) return false;
        for (int i = 0; i < a.files.size(); i++) {
            Social.Found x = a.files.get(i), y = b.files.get(i);
            if (!x.f.equals(y.f) || x.size != y.size || x.time != y.time) return false;
        }
        return true;
    }

    private static String socialHelp(Social.App app) {
        if (Social.isMine(app)) {
            return L.t("可能被删掉、改了名字，或者读不了。点右上角「管理」可以移除，再重新添加。");
        }
        if (app.group == Social.Group.CLOUD) {
            return L.f("启封不联网，没法直接登录%s。先在%s App 里把文件下载到手机，下载好的就会出现在这里，可以直接解压。", L.t(app.label), L.t(app.label))
                    + "\n\n" + L.t("如果下载的文件放在它自己的私有文件夹（Android/data），安卓 11 起别的 App 都看不到。可以在它的设置里把下载位置改到手机的「Download」文件夹。");
        }
        if (app != Social.App.WECHAT && app != Social.App.QQ) {
            return L.f("在 %s 里把文件「保存到手机」或「下载」后，就会出现在这里。", L.t(app.label))
                    + "\n\n" + L.t("为什么：安卓 11 起，系统不允许别的 App 读取") + L.t(app.label) + L.t("自己的文件夹，没保存出来的文件这里看不到。");
        }
        String how = app == Social.App.WECHAT
                ? L.t("在微信里打开文件 → 右上角「…」→「保存到手机」或「用其他应用打开」。\n图片、视频：长按 →「保存」。")
                : L.t("在 QQ 里打开文件 → 右上角「…」→「保存到手机」或「另存为」。\n图片、视频：长按 →「保存」。");
        return L.t("启封只能看到") + L.t(app.label) + L.t("放在公共位置的文件。\n\n")
                + L.t("怎么把文件放出来：\n") + how + L.t("\n（不同版本按钮名字可能略有不同）\n\n")
                + L.t("为什么：安卓 11 起，系统不允许别的 App 读取") + L.t(app.label) + L.t("自己的文件夹，没保存出来的文件这里看不到。");
    }

    private void socialOpen(Social.Found x) {
        if (!x.f.exists()) {
            toast(L.t("这个文件已经不在了"));
            rescanSocial();
            return;
        }
        if (x.cat == Social.Cat.ARCHIVE) loadArchive(x.f, x.name, false);
        else openExternal(x.f);
    }

    private void socialMenu(View anchor, Social.Found x) {
        List<File> one = Collections.singletonList(x.f);
        List<Item> m = new ArrayList<>();
        if (x.cat == Social.Cat.ARCHIVE) m.add(new Item(L.t("解压"), R.drawable.ic_unzip, () -> socialOpen(x)));
        m.add(new Item(L.t("打开所在文件夹"), R.drawable.ic_folder, () -> showInFolder(x.f)));
        m.add(new Item(L.t("分享"), R.drawable.ic_share, () -> share(one)));
        m.add(new Item(L.t("属性"), R.drawable.ic_info, () -> showProps(x.f)));
        Item del = new Item(L.t("删除"), R.drawable.ic_trash, () -> confirmDelete(one, this::rescanSocial));
        del.danger = true;
        del.gap = true;
        m.add(del);
        showMenu(anchor, x.name, m);
    }

    private void rescanSocial() {
        socialFresh.remove(socialApp);
        if (screen == Screen.SOCIAL) showSocial();
    }

    /** 一键清理：当前 App、当前分类里，早于 3 个月 / 半年 / 1 年的文件，先进「最近删除」。 */
    private void socialCleanDialog() {
        Social.Result data = socialData.get(socialApp);
        if (data == null) return;
        long now = System.currentTimeMillis(), day = 24L * 3600 * 1000;
        int[] days = {90, 182, 365};
        String[] when = {L.t("3 个月前的"), L.t("半年前的"), L.t("1 年前的")};
        List<List<Social.Found>> groups = new ArrayList<>();
        String[] items = new String[days.length];
        for (int i = 0; i < days.length; i++) {
            List<Social.Found> g = Social.olderThan(data.files, socialCat, now - days[i] * day);
            groups.add(g);
            items[i] = when[i] + "  ·  " + (g.isEmpty() ? L.t("没有") : g.size() + L.t(" 个，") + fmtSize(Social.bytes(g)));
        }
        String where = L.t(socialApp.label) + (socialCat == Social.Cat.ALL ? "" : L.t("「") + L.t(socialCat.label) + L.t("」"));
        new AlertDialog.Builder(this)
                .setTitle(L.f("清理%s里的旧文件", where))
                .setItems(items, (d, w) -> {
                    List<Social.Found> g = groups.get(w);
                    if (g.isEmpty()) {
                        toast(L.t("没有这么旧的文件"));
                        return;
                    }
                    List<File> fs = new ArrayList<>(g.size());
                    for (Social.Found x : g) fs.add(x.f);
                    confirmDelete(fs, this::rescanSocial);
                })
                .setNegativeButton(L.t("取消"), null)
                .show();
    }

    /** 苹果风格的分段按钮。 */
    private View segmented(String[] labels, int sel, Consumer<Integer> on, float sp) {
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(round(fg(0x1A), 10, 0));
        seg.setPadding(px(2), px(2), px(2), px(2));
        for (int i = 0; i < labels.length; i++) {
            final int m = i;
            boolean isOn = i == sel;
            TextView t = text(L.t(labels[i]), sp, isOn ? INK : MUTED);
            t.setGravity(Gravity.CENTER);
            t.setTypeface(isOn ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            t.setBackground(isOn ? round(fg(0x3D), 8, 0) : null);
            t.setClickable(true);
            t.setOnClickListener(v -> on.accept(m));
            seg.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return seg;
    }

    // ================= 多选（社交文件、大文件共用） =================

    private static int[] scrollOf(ListView lv) {
        if (lv == null) return null;
        View c = lv.getChildAt(0);
        return new int[]{lv.getFirstVisiblePosition(), c == null ? 0 : c.getTop()};
    }

    private void startPicking(Runnable rebuild) {
        picking = true;
        keepScroll = scrollOf(pickLv);
        rebuild.run();
    }

    private void stopPicking() {
        picking = false;
        picked.clear();
        keepScroll = scrollOf(pickLv);
        if (screen == Screen.SOCIAL) showSocial();
        else if (screen == Screen.BIG) showBig();
    }

    private void pickAll(Runnable rebuild) {
        if (pickEntries == null) return;
        boolean all = picked.size() >= pickEntries.size();
        picked.clear();
        if (!all) for (Entry e : pickEntries) picked.add(e.f);
        keepScroll = scrollOf(pickLv);
        rebuild.run();
    }

    private void bindCheck(FileHolder h, boolean show, boolean on) {
        h.check.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        GradientDrawable c = new GradientDrawable();
        c.setShape(GradientDrawable.OVAL);
        c.setColor(on ? ACCENT : Color.TRANSPARENT);
        c.setStroke(px(1.5f), on ? ACCENT : ink(0x66));
        h.check.setBackground(c);
        h.check.setText(on ? "✓" : "");
    }

    /** 文件列表：点开、⋮ 菜单、长按进入多选。 */
    private ListView pickList(List<Entry> entries, java.util.function.IntFunction<String> meta,
                              java.util.function.IntConsumer open, java.util.function.BiConsumer<View, Integer> menu,
                              Runnable rebuild) {
        ListView lv = new ListView(this);
        BaseAdapter ad = new BaseAdapter() {
            @Override
            public int getCount() {
                return entries.size();
            }

            @Override
            public Object getItem(int i) {
                return entries.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                if (v == null) v = makeFileRow();
                FileHolder h = (FileHolder) v.getTag();
                Entry e = entries.get(i);
                h.entry = e;
                bindIcon(h, e);
                h.name.setText(e.name);
                h.meta.setText(meta.apply(i));
                bindCheck(h, picking, picked.contains(e.f));
                h.more.setVisibility(picking ? View.GONE : View.VISIBLE);
                h.more.setOnClickListener(m -> menu.accept(m, i));
                h.line.setVisibility(i == entries.size() - 1 ? View.INVISIBLE : View.VISIBLE);
                return v;
            }
        };
        lv.setAdapter(ad);
        lv.setDivider(null);
        lv.setSelector(new ColorDrawable(Color.TRANSPARENT));
        lv.setBackground(glass(14));
        lv.setClipToOutline(true);
        lv.setOnItemClickListener((pa, v, pos, id) -> {
            if (picking) {
                File f = entries.get(pos).f;
                if (!picked.remove(f)) picked.add(f);
                ad.notifyDataSetChanged();
                if (pickUi != null) pickUi.run();
            } else {
                open.accept(pos);
            }
        });
        lv.setOnItemLongClickListener((pa, v, pos, id) -> {
            if (!picking) {
                picked.add(entries.get(pos).f);
                startPicking(rebuild);
            }
            return true;
        });
        if (keepScroll != null) {
            lv.setSelectionFromTop(keepScroll[0], keepScroll[1]);
            keepScroll = null;
        }
        pickEntries = entries;
        pickLv = lv;
        return lv;
    }

    /** 多选时底部：已选几项 + 分享 + 删除。 */
    private View pickBottom(Runnable afterDelete) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackground(round(MENU, 18, fg(0x24)));
        b.setElevation(px(10));
        b.setPadding(px(16), px(6), px(4), px(6));
        TextView count = text("", 14, INK);
        b.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        View unzip = barButton(R.drawable.ic_unzip, L.t("解压"), ACCENT, () -> batchExtract(new ArrayList<>(picked)));
        b.addView(unzip, new LinearLayout.LayoutParams(px(72), -2));
        View share = barButton(R.drawable.ic_share, L.t("分享"), INK, () -> share(new ArrayList<>(picked)));
        View del = barButton(R.drawable.ic_trash, L.t("删除"), RED, () -> confirmDelete(new ArrayList<>(picked), () -> {
            picking = false;
            picked.clear();
            afterDelete.run();
        }));
        b.addView(share, new LinearLayout.LayoutParams(px(72), -2));
        b.addView(del, new LinearLayout.LayoutParams(px(72), -2));
        pickUi = () -> {
            count.setText(picked.isEmpty() ? L.t("选择项目") : L.t("已选 ") + picked.size() + L.t(" 项"));
            boolean any = !picked.isEmpty();
            unzip.setVisibility(anyArchive(picked) ? View.VISIBLE : View.GONE);
            for (View v : new View[]{share, del}) {
                v.setEnabled(any);
                v.setAlpha(any ? 1f : 0.35f);
            }
        };
        pickUi.run();
        return b;
    }

    private View waiting(String msg) {
        LinearLayout wait = vertical();
        wait.setGravity(Gravity.CENTER);
        ProgressBar pb = new ProgressBar(this);
        pb.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        wait.addView(pb, new LinearLayout.LayoutParams(px(34), px(34)));
        waitText = text(msg, 13, MUTED);
        waitText.setGravity(Gravity.CENTER);
        wait.addView(waitText, margins(-2, -2, 0, 10, 0, 0));
        return wait;
    }

    private View emptyNote(int icon, String title, String sub) {
        LinearLayout empty = vertical();
        empty.setGravity(Gravity.CENTER);
        empty.addView(icon(icon, ink(0x55), 52));
        TextView t = text(title, 16, INK);
        t.setGravity(Gravity.CENTER);
        empty.addView(t, margins(-2, -2, 0, 12, 0, 0));
        if (sub != null) {
            TextView s2 = text(sub, 13, MUTED);
            s2.setGravity(Gravity.CENTER);
            empty.addView(s2, margins(-2, -2, 0, 6, 0, 0));
        }
        return empty;
    }

    /** 打开一个文件：压缩包在启封里打开，别的交给其他 App。 */
    private void openFile(File f) {
        if (!f.exists()) {
            toast(L.t("这个文件已经不在了"));
            return;
        }
        if (Archives.isArchiveName(f.getName())) loadArchive(f, f.getName(), false);
        else openExternal(f);
    }

    private void fileMenu(View anchor, File f, Runnable afterDelete) {
        List<File> one = Collections.singletonList(f);
        List<Item> m = new ArrayList<>();
        if (Archives.isArchiveName(f.getName())) m.add(new Item(L.t("解压"), R.drawable.ic_unzip, () -> openFile(f)));
        m.add(new Item(L.t("打开所在文件夹"), R.drawable.ic_folder, () -> showInFolder(f)));
        m.add(new Item(L.t("分享"), R.drawable.ic_share, () -> share(one)));
        m.add(new Item(L.t("属性"), R.drawable.ic_info, () -> showProps(f)));
        Item del = new Item(L.t("删除"), R.drawable.ic_trash, () -> confirmDelete(one, afterDelete));
        del.danger = true;
        del.gap = true;
        m.add(del);
        showMenu(anchor, f.getName(), m);
    }

    // ================= 页面：大文件 =================

    private void openBig() {
        picking = false;
        picked.clear();
        bigFresh = false;
        showBig();
    }

    private void rescanBig() {
        bigFresh = false;
        if (screen == Screen.BIG) {
            keepScroll = scrollOf(pickLv);
            showBig();
        }
    }

    private void showBig() {
        screen = Screen.BIG;
        closeMenuNow();
        LinearLayout col = vertical();
        LinearLayout bar = (LinearLayout) topBar(L.t("大文件"), L.f("手机里最占空间的 %d 个文件", BIG_N));
        col.addView(bar);
        if (!hasAllFiles()) {
            col.addView(permissionCard(), margins(-1, -2, 16, 8, 16, 0));
            setScreen(col);
            return;
        }
        LinearLayout in = vertical();
        in.setPadding(px(16), 0, px(16), 0);
        col.addView(in, new LinearLayout.LayoutParams(-1, 0, 1));

        if (!bigFresh) {
            bigFresh = true;
            final int gen = ++bigGen;
            final File root = Environment.getExternalStorageDirectory();
            scanExec.execute(() -> {
                if (gen != bigGen) return;
                List<Storage.F> r = Storage.largest(root, BIG_N, () -> gen != bigGen);
                ui.post(() -> {
                    if (gen != bigGen) return;
                    bigData = r;
                    if (screen == Screen.BIG) {
                        keepScroll = scrollOf(pickLv);
                        showBig();
                    }
                });
            });
        }
        List<Storage.F> data = bigData;
        if (data == null) {
            in.addView(waiting(L.t("正在统计…")), new LinearLayout.LayoutParams(-1, 0, 1));
            setScreen(col);
            return;
        }
        List<Storage.F> shown = new ArrayList<>();
        for (Storage.F x : data) if (x.f.exists()) shown.add(x);
        if (shown.isEmpty()) {
            in.addView(emptyNote(R.drawable.ic_bars, L.t("没找到文件"), null), new LinearLayout.LayoutParams(-1, 0, 1));
            setScreen(col);
            return;
        }
        if (picking) {
            bar.addView(navText(L.t("全选"), false, v -> pickAll(this::showBig)));
            bar.addView(navText(L.t("完成"), true, v -> stopPicking()));
        } else {
            bar.addView(navText(L.t("选择"), false, v -> startPicking(this::showBig)));
        }
        long free = Environment.getExternalStorageDirectory().getUsableSpace();
        in.addView(text(L.f("这些一共 %s · 手机还剩 %s 可用", fmtSize(Storage.bytes(shown)), fmtSize(free)), 12.5f, MUTED),
                margins(-1, -2, 2, 2, 0, 10));
        List<Entry> entries = new ArrayList<>(shown.size());
        for (Storage.F x : shown) entries.add(new Entry(x.f, false, x.size, x.time));
        ListView lv = pickList(entries, i -> {
            Storage.F x = shown.get(i);
            File dir = x.f.getParentFile();
            return fmtSize(x.size) + " · " + fmtDate(x.time) + (dir == null ? "" : " · " + displayPath(dir));
        }, i -> openFile(shown.get(i).f), (m, i) -> fileMenu(m, shown.get(i).f, this::rescanBig), this::showBig);
        FrameLayout box = new FrameLayout(this);
        box.addView(lv, new FrameLayout.LayoutParams(-1, -2));
        in.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));
        if (picking) {
            in.addView(pickBottom(this::rescanBig), margins(-1, -2, 0, 8, 0, 12));
        } else {
            TextView foot = text(L.t("不含隐藏文件夹和 Android/data（系统不让看）"), 11.5f, MUTED);
            foot.setGravity(Gravity.CENTER);
            in.addView(foot, margins(-1, -2, 0, 8, 0, 14));
        }
        setScreen(col);
    }

    // ================= 页面：重复文件 =================

    private void openDup() {
        picking = false;
        picked.clear();
        if (dupData == null) dupFresh = false;
        dupLv = null;
        showDup();
    }

    private void showDup() {
        int[] at = scrollOf(dupLv);
        dupLv = null;
        screen = Screen.DUP;
        closeMenuNow();
        LinearLayout col = vertical();
        LinearLayout bar = (LinearLayout) topBar(L.t("重复文件"), L.t("内容完全一样的文件"));
        col.addView(bar);
        if (!hasAllFiles()) {
            col.addView(permissionCard(), margins(-1, -2, 16, 8, 16, 0));
            setScreen(col);
            return;
        }
        LinearLayout in = vertical();
        in.setPadding(px(16), 0, px(16), 0);
        col.addView(in, new LinearLayout.LayoutParams(-1, 0, 1));

        if (!dupFresh) {
            dupFresh = true;
            dupData = null;
            dupStatus = L.t("正在列出文件…");
            final int gen = ++dupGen;
            final File root = Environment.getExternalStorageDirectory();
            final long[] last = {0};
            scanExec.execute(() -> {
                if (gen != dupGen) return;
                List<List<Storage.F>> r = Storage.duplicates(root, DUP_MIN, () -> gen != dupGen, (phase, done, total) -> {
                    long now = SystemClock.uptimeMillis();
                    if (now - last[0] < 250) return;
                    last[0] = now;
                    String st = phase == 0 ? L.f("正在列出文件… %d", done) : L.f("正在比对 %d / %d", done, total);
                    ui.post(() -> {
                        if (gen != dupGen) return;
                        dupStatus = st;
                        if (screen == Screen.DUP && waitText != null) waitText.setText(st);
                    });
                });
                ui.post(() -> {
                    if (gen != dupGen || r == null) return;
                    dupData = r;
                    if (screen == Screen.DUP) showDup();
                });
            });
        }
        List<List<Storage.F>> data = dupData;
        if (data == null) {
            in.addView(waiting(dupStatus), new LinearLayout.LayoutParams(-1, 0, 1));
            TextView foot = text(L.t("第一次可能要一两分钟，文件多的话更久"), 11.5f, MUTED);
            foot.setGravity(Gravity.CENTER);
            in.addView(foot, margins(-1, -2, 0, 8, 0, 14));
            setScreen(col);
            return;
        }
        bar.addView(navText(L.t("重新扫描"), false, v -> {
            dupFresh = false;
            showDup();
        }));
        List<List<Storage.F>> groups = Storage.current(data);
        if (groups.isEmpty()) {
            in.addView(emptyNote(R.drawable.ic_copy, L.t("没有发现重复文件"), L.t("只比较 16 KB 以上的文件，不含隐藏文件夹")),
                    new LinearLayout.LayoutParams(-1, 0, 1));
            setScreen(col);
            return;
        }
        long save = Storage.wastedAll(groups);
        in.addView(text(L.f("%d 组重复 · 只留一份可以省出 %s", groups.size(), fmtSize(save)), 12.5f, MUTED),
                margins(-1, -2, 2, 2, 0, 10));

        Set<Storage.F> keepers = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        List<Object> rows = new ArrayList<>();
        for (List<Storage.F> g : groups) {
            keepers.add(g.get(0));        // 每组最早的一份（已经按时间排好）
            rows.add(g);
            rows.addAll(g);
        }
        ListView lv = new ListView(this);
        lv.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() {
                return rows.size();
            }

            @Override
            public Object getItem(int i) {
                return rows.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public int getViewTypeCount() {
                return 2;
            }

            @Override
            public int getItemViewType(int i) {
                return rows.get(i) instanceof List ? 0 : 1;
            }

            @Override
            public boolean isEnabled(int i) {
                return getItemViewType(i) == 1;
            }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                Object o = rows.get(i);
                if (o instanceof List) {
                    List<?> g = (List<?>) o;
                    TextView t = v instanceof TextView ? (TextView) v : text("", 12.5f, ACCENT);
                    t.setPadding(px(16), px(i == 0 ? 12 : 18), px(16), px(4));
                    t.setText(L.f("%d 份一样的 · 每份 %s", g.size(), fmtSize(((Storage.F) g.get(0)).size)));
                    return t;
                }
                if (v == null) v = makeFileRow();
                FileHolder h = (FileHolder) v.getTag();
                Storage.F x = (Storage.F) o;
                Entry e = new Entry(x.f, false, x.size, x.time);
                h.entry = e;
                bindIcon(h, e);
                h.name.setText(x.f.getName());
                boolean keep = keepers.contains(x);
                File dir = x.f.getParentFile();
                h.meta.setText((keep ? L.t("保留 · ") : "") + fmtDate(x.time) + (dir == null ? "" : " · " + displayPath(dir)));
                h.meta.setTextColor(keep ? ACCENT : MUTED);
                h.check.setVisibility(View.GONE);
                h.more.setVisibility(View.VISIBLE);
                h.more.setOnClickListener(m -> fileMenu(m, x.f, () -> showDup()));
                boolean lastInGroup = i + 1 >= rows.size() || rows.get(i + 1) instanceof List;
                h.line.setVisibility(lastInGroup ? View.INVISIBLE : View.VISIBLE);
                return v;
            }
        });
        lv.setDivider(null);
        lv.setSelector(new ColorDrawable(Color.TRANSPARENT));
        lv.setBackground(glass(14));
        lv.setClipToOutline(true);
        lv.setOnItemClickListener((pa, v, pos, id) -> {
            Object o = rows.get(pos);
            if (o instanceof Storage.F) openFile(((Storage.F) o).f);
        });
        if (at != null) lv.setSelectionFromTop(at[0], at[1]);
        dupLv = lv;
        FrameLayout box = new FrameLayout(this);
        box.addView(lv, new FrameLayout.LayoutParams(-1, -2));
        in.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView clean = button(L.f("一键清理 · 省出 %s", fmtSize(save)), true);
        clean.setOnClickListener(v -> dupCleanDialog(groups));
        in.addView(clean, margins(-1, px(52), 0, 10, 0, 12));
        setScreen(col);
    }

    private void dupCleanDialog(List<List<Storage.F>> shown) {
        List<List<Storage.F>> groups = Storage.current(shown);      // 列表显示出来之后也可能又改过
        List<File> del = Storage.extras(groups);
        if (del.isEmpty()) {
            showDup();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(L.t("一键清理重复文件"))
                .setMessage(L.f("每组保留最早的一份，其余 %d 个文件（%s）放进「最近删除」，30 天内可以恢复。", del.size(), fmtSize(Storage.wastedAll(groups))))
                .setPositiveButton(L.t("清理"), (d, w) -> moveToTrash(Storage.extras(Storage.current(groups)), false, this::showDup))
                .setNegativeButton(L.t("取消"), null)
                .show();
    }

    // ================= 桌面快捷方式 =================

    private void updateShortcuts() {
        try {
            android.content.pm.ShortcutManager sm = getSystemService(android.content.pm.ShortcutManager.class);
            if (sm == null) return;
            List<android.content.pm.ShortcutInfo> l = new ArrayList<>();
            l.add(shortcut("trash", L.t("最近删除"), R.drawable.ic_trash, 0xFF8A877F));
            l.add(shortcut("social", L.t("社交文件"), R.drawable.ic_chat, 0xFF3FA36B));
            l.add(shortcut("big", L.t("大文件"), R.drawable.ic_bars, 0xFF4F7FD9));
            l.add(shortcut("dup", L.t("重复文件"), R.drawable.ic_copy, 0xFF9A6FD0));
            int max = sm.getMaxShortcutCountPerActivity();
            sm.setDynamicShortcuts(max > 0 && l.size() > max ? l.subList(0, max) : l);
        } catch (Exception ignored) {
        }
    }

    private android.content.pm.ShortcutInfo shortcut(String id, String label, int icon, int color) {
        Intent i = new Intent(this, MainActivity.class).setAction(ACTION_GO).putExtra("go", id);
        int size = 216;   // 自适应图标的画布，中间三分之一多一点放图案
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(bmp);
        c.drawColor(color);
        android.graphics.drawable.Drawable d = getDrawable(icon).mutate();
        d.setTint(Color.WHITE);
        int g = 84, o = (size - g) / 2;
        d.setBounds(o, o, o + g, o + g);
        d.draw(c);
        return new android.content.pm.ShortcutInfo.Builder(this, id)
                .setShortLabel(label)
                .setIcon(android.graphics.drawable.Icon.createWithAdaptiveBitmap(bmp))
                .setIntent(i)
                .build();
    }


    // ================= 页面：设置 =================

    /** 0 跟随系统，1 简体中文，2 English */
    private void applyLang() {
        if (!prefs.contains("language") && prefs.contains("lang")) {   // v2.3 存的是数字：1 简体，2 English
            int old = prefs.getInt("lang", 0);
            prefs.edit().putString("language", old == 1 ? "zh" : old == 2 ? "en" : "").remove("lang").apply();
        }
        L.set(prefs.getString("language", ""));
        updateShortcuts();   // 快捷方式的名字跟着语言变
    }

    private boolean mascotOn() {
        return Mascot.available() && prefs.getBoolean("mascot", true);
    }

    private void showSettings() {
        screen = Screen.SETTINGS;
        closeMenuNow();
        LinearLayout page = vertical();
        page.addView(topBar(L.t("设置"), null));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = vertical();
        col.setPadding(px(16), px(4), px(16), px(40));
        sv.addView(col);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        // 语言
        col.addView(sectionLabel(L.t("语言")));
        LinearLayout g1 = settingsGroup();
        String chosen = prefs.getString("language", "");
        for (int i = 0; i < L.CODES.length; i++) {
            String code = L.CODES[i];
            if (i > 0) g1.addView(divider(16));
            g1.addView(choiceRow(i == 0 ? L.t(L.NAMES[0]) : L.NAMES[i], code.equals(chosen), () -> {
                prefs.edit().putString("language", code).apply();
                applyLang();
                showSettings();
            }));
        }
        col.addView(g1);

        // 外观（吉祥物开关只有自用版有）
        col.addView(sectionLabel(L.t("外观")));
        LinearLayout g2 = settingsGroup();
        String theme = prefs.getString("theme", "dark");
        String[] themes = {"system", "light", "dark"};
        String[] themeNames = {L.t("跟随系统"), L.t("浅色"), L.t("深色")};
        for (int i = 0; i < themes.length; i++) {
            String code = themes[i];
            if (i > 0) g2.addView(divider(16));
            g2.addView(choiceRow(themeNames[i], code.equals(theme), () -> {
                prefs.edit().putString("theme", code).apply();
                if (wantDark() != DARK) recreate();
                else showSettings();
            }));
        }
        if (Mascot.available()) {
            g2.addView(divider(16));
            g2.addView(switchRow(Mascot.switchTitle(), Mascot.switchSub(), prefs.getBoolean("mascot", true),
                    on -> prefs.edit().putBoolean("mascot", on).apply()));
        }
        col.addView(g2);

        // 解压
        col.addView(sectionLabel(L.t("解压")));
        LinearLayout g3 = settingsGroup();
        g3.setPadding(px(14), px(12), px(14), px(12));
        g3.addView(text(L.t("在文件管理里打开压缩包时，默认解压到"), 14, INK));
        boolean here = prefs.getBoolean("extractHere", true);
        g3.addView(segmented(new String[]{"压缩包旁边", "Download/启封"}, here ? 0 : 1, i -> {
            prefs.edit().putBoolean("extractHere", i == 0).apply();
            showSettings();
        }, 13), margins(-1, px(34), 0, 10, 0, 0));
        TextView note = text(L.t("从微信、QQ 等别的 App 打开的压缩包，总是解压到 Download/启封。"), 12, MUTED);
        note.setLineSpacing(px(2), 1f);
        g3.addView(note, margins(-1, -2, 0, 8, 0, 0));
        col.addView(g3);

        // 缓存
        col.addView(sectionLabel(L.t("缓存")));
        LinearLayout g4 = settingsGroup();
        long tmp = 0;
        try {
            tmp = FileOps.measure(getCacheDir())[0];
        } catch (Exception ignored) {
        }
        long cache = (long) thumbs.size() * 1024 + tmp;
        g4.addView(actionRow(L.t("缩略图和临时文件"), fmtSize(cache), L.t("清空"), () -> {
            thumbs.evictAll();
            thumbFailed.clear();
            File[] fs = getCacheDir().listFiles();
            if (fs != null && archFile == null) for (File f : fs) FileOps.deleteRecursive(f);
            toast(L.t("已清空"));
            showSettings();
        }));
        col.addView(g4);

        // 闪退记录
        col.addView(sectionLabel(L.t("闪退记录")));
        LinearLayout g6 = settingsGroup();
        g6.addView(switchRow(L.t("记录闪退原因"), L.t("只存在手机里，只记出错的代码位置，不含文件名和个人信息"),
                prefs.getBoolean("crashLog", true), on -> {
                    prefs.edit().putBoolean("crashLog", on).apply();
                    if (!on) {
                        CrashLog.clear(crashDir());
                        showSettings();
                    }
                }));
        int nCrash = CrashLog.list(crashDir()).size();
        g6.addView(divider(16));
        if (nCrash > 0) {
            g6.addView(actionRow(L.t("最近的闪退"), L.f("%d 条", nCrash), L.t("查看"), this::showCrashLogs));
        } else {
            g6.addView(infoRow(L.t("最近的闪退"), L.t("没有"), null));
        }
        col.addView(g6);
        TextView crashNote = text(L.t("最多留 3 条，30 天后自动删除。启封不联网，记录不会自己发出去。"), 12, MUTED);
        crashNote.setLineSpacing(px(2), 1f);
        crashNote.setPadding(px(14), px(6), px(14), 0);
        col.addView(crashNote);

        // 关于
        col.addView(sectionLabel(L.t("关于")));
        LinearLayout g5 = settingsGroup();
        String ver = "";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        g5.addView(infoRow(L.t("版本"), "v" + ver, null));
        g5.addView(divider(16));
        g5.addView(infoRow(L.t("隐私"), L.t("没有联网权限，文件只在手机上处理"), null));
        g5.addView(divider(16));
        g5.addView(infoRow(L.t("开源许可"), "Apache-2.0", this::showLicenses));
        g5.addView(divider(16));
        g5.addView(infoRow("GitHub", L.t("点一下复制地址"), () -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("GitHub", GITHUB));
            toast(L.t("已复制，可以粘贴到浏览器打开"));
        }));
        col.addView(g5);

        TextView foot = text(L.t("启封") + " · " + GITHUB.replace("https://", ""), 11.5f, MUTED);
        foot.setGravity(Gravity.CENTER);
        col.addView(foot, margins(-1, -2, 0, 22, 0, 0));
        setScreen(page);
    }

    private LinearLayout settingsGroup() {
        LinearLayout g = vertical();
        g.setBackground(glass(14));
        g.setClipToOutline(true);
        return g;
    }

    /** 单选的一行：名字 + 选中时右边一个勾。 */
    private View choiceRow(String title, boolean on, Runnable click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), px(10), px(16), px(10));
        r.setMinimumHeight(px(48));
        r.addView(text(title, 15.5f, INK), new LinearLayout.LayoutParams(0, -2, 1));
        TextView check = text(on ? "✓" : "", 17, ACCENT);
        r.addView(check);
        r.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), fg(0x14)));
        r.setClickable(true);
        r.setOnClickListener(v -> click.run());
        return r;
    }

    private View switchRow(String title, String sub, boolean on, Consumer<Boolean> changed) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), px(10), px(12), px(10));
        r.setMinimumHeight(px(56));
        LinearLayout c = vertical();
        c.addView(text(title, 15.5f, INK));
        if (sub != null) c.addView(text(sub, 12, MUTED), margins(-1, -2, 0, 1, 0, 0));
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(on);
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{0xFFFFFFFF, 0xFFBDB8AE}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{ACCENT, fg(0x40)}));
        sw.setOnCheckedChangeListener((b, v) -> changed.accept(v));
        r.addView(sw);
        r.setOnClickListener(v -> sw.toggle());
        return r;
    }

    private View actionRow(String title, String value, String action, Runnable click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), px(10), px(12), px(10));
        r.setMinimumHeight(px(56));
        LinearLayout c = vertical();
        c.addView(text(title, 15.5f, INK));
        c.addView(text(value, 12, MUTED), margins(-1, -2, 0, 1, 0, 0));
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = text(action, 14, ACCENT);
        b.setPadding(px(14), px(8), px(14), px(8));
        b.setBackground(ripple(round(0x1FD97757, 10, 0), fg(0x22)));
        b.setClickable(true);
        b.setOnClickListener(v -> click.run());
        r.addView(b);
        return r;
    }

    private View infoRow(String title, String value, Runnable click) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), px(12), px(12), px(12));
        r.setMinimumHeight(px(50));
        r.addView(text(title, 15.5f, INK), new LinearLayout.LayoutParams(-2, -2));
        TextView v = text(value, 13, MUTED);
        v.setGravity(Gravity.END);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = px(12);
        r.addView(v, lp);
        if (click != null) {
            r.addView(icon(R.drawable.ic_chevron_right, ink(0x66), 18));
            r.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), fg(0x14)));
            r.setClickable(true);
            r.setOnClickListener(x -> click.run());
        }
        return r;
    }

    private void showLicenses() {
        String msg = L.t("启封自己的代码以 Apache License 2.0 开源。") + "\n\n"
                + L.t("用到的第三方组件：") + "\n"
                + "· zip4j — Apache-2.0\n"
                + "· Apache Commons Compress / IO / Lang3 — Apache-2.0\n"
                + "· XZ for Java — 0BSD\n"
                + "· AndroidX Core — Apache-2.0\n"
                + "· UnRAR (RarLab) — " + L.t("UnRAR 许可：只能用来解压 RAR，不能用来做 RAR 压缩软件") + "\n\n"
                + L.t("完整条款见 GitHub 仓库里的 LICENSE 和 NOTICE 文件。");
        alert(L.t("开源许可"), msg);
    }

    // ================= 页面：最近删除 =================

    private void showTrash() {
        screen = Screen.TRASH;
        closeMenuNow();
        LinearLayout col = vertical();
        LinearLayout bar = (LinearLayout) topBar(L.t("最近删除"), L.t("30 天后自动彻底删除"));
        col.addView(bar);
        List<Trash.Item> list = trash.list();
        if (!list.isEmpty()) {
            bar.addView(navText(L.t("全部清空"), false, v -> new AlertDialog.Builder(this)
                    .setTitle(L.t("彻底删除全部 ") + list.size() + L.t(" 项？"))
                    .setMessage(L.t("彻底删除后就找不回来了。"))
                    .setPositiveButton(L.t("彻底删除"), (d, w) -> {
                        showWorking(L.t("正在清空…"), false);
                        exec.execute(() -> {
                            for (Trash.Item it : list) trash.purge(it);
                            ui.post(() -> {
                                hideWorking();
                                showTrash();
                            });
                        });
                    })
                    .setNegativeButton(L.t("取消"), null)
                    .show()));
        }
        if (list.isEmpty()) {
            LinearLayout empty = vertical();
            empty.setGravity(Gravity.CENTER);
            empty.addView(icon(R.drawable.ic_trash, ink(0x55), 52));
            TextView et = text(L.t("这里是空的\n删掉的东西会在这里放 30 天，可以随时恢复"), 14, MUTED);
            et.setGravity(Gravity.CENTER);
            et.setLineSpacing(px(3), 1f);
            empty.addView(et, margins(-2, -2, 0, 10, 0, 0));
            col.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
            setScreen(col);
            return;
        }
        long now = System.currentTimeMillis();
        ListView lv = new ListView(this);
        lv.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() {
                return list.size();
            }

            @Override
            public Object getItem(int i) {
                return list.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                if (v == null) v = makeFileRow();
                FileHolder h = (FileHolder) v.getTag();
                Trash.Item it = list.get(i);
                h.entry = null;
                h.icon.setImageDrawable(it.file.isDirectory() ? FileIcon.folder() : FileIcon.forName(it.file.getName()));
                h.name.setText(it.file.getName());
                File from = new File(it.origin).getParentFile();
                h.meta.setText(L.t("剩 ") + it.daysLeft(now) + L.t(" 天 · 来自 ") + (from == null ? "" : displayPath(from)));
                h.meta.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                h.check.setVisibility(View.GONE);
                h.more.setVisibility(View.VISIBLE);
                h.more.setOnClickListener(x -> trashMenu(x, it));
                h.line.setVisibility(i == list.size() - 1 ? View.INVISIBLE : View.VISIBLE);
                return v;
            }
        });
        lv.setDivider(null);
        lv.setSelector(new ColorDrawable(Color.TRANSPARENT));
        lv.setBackground(glass(14));
        lv.setClipToOutline(true);
        lv.setOnItemClickListener((p, v, pos, id) -> trashMenu(((FileHolder) v.getTag()).more, list.get(pos)));
        FrameLayout box = new FrameLayout(this);
        box.addView(lv, new FrameLayout.LayoutParams(-1, -2));
        col.addView(box, margins(-1, 0, 16, 4, 16, 16, 1));
        setScreen(col);
    }

    private void trashMenu(View anchor, Trash.Item it) {
        List<Item> m = new ArrayList<>();
        m.add(new Item(L.t("恢复"), R.drawable.ic_unzip, () -> {
            showWorking(L.t("正在恢复…"), false);
            exec.execute(() -> {
                try {
                    File back = trash.restore(it, NOOP);
                    ui.post(() -> {
                        hideWorking();
                        scan(back);
                        toast(L.t("已恢复到「") + displayPath(back.getParentFile()) + L.t("」"));
                        showTrash();
                    });
                } catch (Exception e) {
                    ui.post(() -> {
                        hideWorking();
                        alert(L.t("恢复失败"), describeOp(e));
                    });
                }
            });
        }));
        Item del = new Item(L.t("彻底删除"), R.drawable.ic_trash, () -> new AlertDialog.Builder(this)
                .setTitle(L.t("彻底删除「") + it.file.getName() + L.t("」？"))
                .setMessage(L.t("彻底删除后就找不回来了。"))
                .setPositiveButton(L.t("彻底删除"), (d, w) -> {
                    showWorking(L.t("正在删除…"), false);     // 大文件夹删得久，放后台，免得界面卡死
                    exec.execute(() -> {
                        trash.purge(it);
                        ui.post(() -> {
                            hideWorking();
                            showTrash();
                        });
                    });
                })
                .setNegativeButton(L.t("取消"), null)
                .show());
        del.danger = true;
        del.gap = true;
        m.add(del);
        showMenu(anchor, it.file.getName(), m);
    }

    /** 让相册等 App 马上看到新文件。 */
    private void scan(File f) {
        if (f == null) return;
        List<String> paths = new ArrayList<>();
        collect(f, paths, 0);
        if (!paths.isEmpty()) MediaScannerConnection.scanFile(getApplicationContext(), paths.toArray(new String[0]), null, null);
    }

    private static void collect(File f, List<String> out, int depth) {
        if (depth > 16 || out.size() > 500) return;
        if (f.isDirectory()) {
            File[] k = f.listFiles();
            if (k != null) for (File c : k) collect(c, out, depth + 1);
        } else {
            out.add(f.getAbsolutePath());
        }
    }

    // ================= 页面：压缩包内容 =================

    private void showArchive() {
        screen = Screen.ARCHIVE;
        closeMenuNow();
        LinearLayout col = vertical();
        LinearLayout bar = (LinearLayout) topBar(archName, null);
        if (archOutside && archTemp && !archPicking) bar.getChildAt(0).setOnClickListener(v -> leaveReceived());
        col.addView(bar);

        int files = 0;
        boolean enc = false;
        List<Row> rows = new ArrayList<>();
        for (Archives.Item it : items) {
            if (it.encrypted) enc = true;
            if (it.dir) continue;
            files++;
            String p = it.path.replace('\\', '/');
            while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
            int slash = p.lastIndexOf('/');
            String fname = slash >= 0 ? p.substring(slash + 1) : p;
            String parent = slash >= 0 ? p.substring(0, slash) : "";
            rows.add(new Row(iconFor(fname, false), fname, parent, it.size >= 0 ? fmtSize(it.size) : "", it));
        }
        final ListView[] lvRef = new ListView[1];
        if (!rows.isEmpty()) {
            if (archPicking) {
                bar.addView(navText(L.t("全选"), false, v -> {
                    if (archPicked.size() == rows.size()) archPicked.clear();
                    else for (Row r : rows) archPicked.add(((Archives.Item) r.tag).path);
                    if (lvRef[0] != null) ((BaseAdapter) lvRef[0].getAdapter()).notifyDataSetChanged();
                    if (archPickUi != null) archPickUi.run();
                }));
                bar.addView(navText(L.t("完成"), true, v -> {
                    archPicking = false;
                    archPicked.clear();
                    keepScroll = scrollOf(lvRef[0]);
                    showArchive();
                }));
            } else {
                bar.addView(navText(L.t("选择"), false, v -> {
                    archPicking = true;
                    keepScroll = scrollOf(lvRef[0]);
                    showArchive();
                }));
            }
        }
        if (password != null) enc = true;
        StringBuilder meta = new StringBuilder(Archives.label(archKind));
        meta.append(" · ").append(files).append(L.t(" 个文件"));
        if (totalBytes > 0) meta.append(L.t(" · 解压后约 ")).append(fmtSize(totalBytes));
        if (enc) meta.append(L.t(" · 🔒 有密码"));
        TextView m = text(meta.toString(), 13, MUTED);
        col.addView(m, margins(-1, -2, 20, 0, 20, 10));
        String warn = null;
        long freeDl = outputRoot().getParentFile() != null ? outputRoot().getParentFile().getUsableSpace() : 0;
        if (totalBytes > 0 && freeDl > 0 && totalBytes > freeDl - KEEP_FREE) {
            warn = L.t("⚠ 手机空间不够：解压后要 ") + fmtSize(totalBytes) + L.t("，只剩 ") + fmtSize(freeDl);
        } else if (bombRatio() > 0) {
            warn = L.t("⚠ 解压后是压缩包的 ") + bombRatio() + L.t(" 倍，大小有点离谱，可能是「压缩炸弹」");
        }
        if (warn != null) {
            TextView w = text(warn, 13, RED);
            w.setPadding(px(12), px(8), px(12), px(8));
            w.setBackground(round(0x1FFF6B5E, 10, 0));
            col.addView(w, margins(-1, -2, 16, 0, 16, 10));
        }
        TextView hint = text("", 12.5f, ACCENT);
        if (archPicking) col.addView(hint, margins(-1, -2, 20, 0, 20, 8));

        if (rows.isEmpty()) {
            TextView empty = text(L.t("压缩包里是空的"), 14, MUTED);
            empty.setGravity(Gravity.CENTER);
            col.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            ListView lv = list(rows, r -> {
                Archives.Item it = (Archives.Item) r.tag;
                if (archPicking) {
                    if (!archPicked.remove(it.path)) archPicked.add(it.path);
                    ((BaseAdapter) lvRef[0].getAdapter()).notifyDataSetChanged();
                    if (archPickUi != null) archPickUi.run();
                } else {
                    openItem(it, r.title);
                }
            }, r -> {
                if (archPicking) return;
                archPicking = true;
                archPicked.add(((Archives.Item) r.tag).path);
                keepScroll = scrollOf(lvRef[0]);
                showArchive();
            }, r -> archPicking ? archPicked.contains(((Archives.Item) r.tag).path) : null);
            lvRef[0] = lv;
            if (keepScroll != null) {
                lv.setSelectionFromTop(keepScroll[0], keepScroll[1]);
                keepScroll = null;
            }
            col.addView(lv, margins(-1, 0, 16, 0, 16, 0, 1));
        }

        // 从文件管理里打开的压缩包：可以直接解压到它所在的文件夹
        List<TextView> goes = new ArrayList<>();
        File here = !archTemp && archFile != null ? archFile.getParentFile() : null;
        if (here != null && !here.equals(outputRoot())) {
            TextView where = text(L.t("当前文件夹：") + displayPath(here), 12, MUTED);
            where.setSingleLine(true);
            where.setEllipsize(TextUtils.TruncateAt.START);
            col.addView(where, margins(-1, -2, 20, 10, 20, 0));
            boolean hereFirst = prefs.getBoolean("extractHere", true);   // 设置里可以改默认
            TextView goHere = button(L.t("解压到当前文件夹"), hereFirst);
            goHere.setOnClickListener(v -> startExtract(here));
            TextView goDl = button(L.t("解压到 Download/启封"), !hereFirst);
            goDl.setOnClickListener(v -> startExtract(outputRoot()));
            col.addView(hereFirst ? goHere : goDl, margins(-1, px(54), 16, 8, 16, 0));
            col.addView(hereFirst ? goDl : goHere, margins(-1, px(48), 16, 10, 16, 0));
            goes.add(goHere);
            goes.add(goDl);
        } else {
            TextView go = button(L.t("解压到 Download/启封"), true);
            go.setOnClickListener(v -> startExtract(outputRoot()));
            col.addView(go, margins(-1, px(54), 16, 12, 16, 0));
            goes.add(go);
        }
        TextView other = text(L.t("解压到其他位置…"), 14, ACCENT);
        other.setGravity(Gravity.CENTER);
        other.setPadding(0, px(10), 0, px(12));
        other.setClickable(true);
        other.setOnClickListener(v -> {
            String last = prefs.getString("lastExtractDir", null);
            File start = last != null && new File(last).isDirectory() ? new File(last) : defaultOut();
            pickFolder(L.t("解压到哪里"), start, dir -> {
                prefs.edit().putString("lastExtractDir", dir.getAbsolutePath()).apply();
                startExtract(dir);
            });
        });
        col.addView(other, new LinearLayout.LayoutParams(-1, -2));
        goes.add(other);
        archPickUi = () -> {
            int n = archPicked.size();
            hint.setText(n == 0 ? L.t("点文件勾选，只解压需要的") : L.f("已选 %d 个 · 只解压选中的", n));
            boolean ok = !archPicking || n > 0;
            for (TextView b : goes) {
                b.setEnabled(ok);
                b.setAlpha(ok ? 1f : 0.4f);
            }
        };
        archPickUi.run();
        setScreen(col);
    }

    /** 默认解压到哪：设置里选的「压缩包旁边」只对文件管理里打开的压缩包有效。 */
    private File defaultOut() {
        File here = !archTemp && archFile != null ? archFile.getParentFile() : null;
        if (here != null && !here.equals(outputRoot()) && prefs.getBoolean("extractHere", true)) return here;
        return outputRoot();
    }

    private static String extOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 点压缩包里的一个文件：图片、文字直接看；别的问一下怎么办。 */
    private void openItem(Archives.Item it, String fname) {
        String ext = extOf(fname);
        if (IMG_EXT.contains(ext)) {
            extractOne(it, f -> showImage(f, fname));
            return;
        }
        if (TXT_EXT.contains(ext)) {
            extractOne(it, f -> showText(f, fname));
            return;
        }
        String[] acts = {L.t("用其他应用打开"), L.t("只解压这一个")};
        new AlertDialog.Builder(this)
                .setTitle(fname)
                .setItems(acts, (d, w) -> {
                    if (w == 0) {
                        extractOne(it, this::openExternal);
                    } else {
                        archPicking = true;
                        archPicked.clear();
                        archPicked.add(it.path);
                        showArchive();
                        startExtract(defaultOut());
                    }
                })
                .setNegativeButton(L.t("取消"), null)
                .show();
    }

    /** 只把压缩包里的这一个文件解到 App 缓存（看完不用管，下次打开 App 自动清掉）。 */
    private void extractOne(Archives.Item it, Consumer<File> done) {
        if (archFile == null) return;
        if (it.encrypted && password == null) {
            askPassword(false, () -> extractOne(it, done), null);
            return;
        }
        long free = getCacheDir().getUsableSpace();
        if (it.size > 0 && free > 0 && it.size > free - KEEP_FREE) {
            alert(L.t("手机空间不够"), L.t("解压后大约要 ") + fmtSize(it.size) + L.t("，手机只剩 ") + fmtSize(free)
                    + L.t(" 可用（还要给系统留一点）。\n\n先清理一些空间再解压。"));
            return;
        }
        final File f = archFile;
        final String name = archName;
        final Archives.Kind k = archKind;
        final char[] pw = password;
        final File dir = new File(getCacheDir(), "in_pv");
        cancel = false;
        showWorking(L.t("正在读取…"), true);
        exec.execute(() -> {
            final long[] since = {0};
            final boolean[] low = {false};
            Archives.Progress p = new Archives.Progress() {
                @Override
                public boolean cancelled() {
                    return cancel || low[0];
                }

                @Override
                public void onFile(String n) {
                }

                @Override
                public void onBytes(long n) {
                    since[0] += n;
                    if (since[0] >= 32L * 1024 * 1024) {   // 大小可能是假的：边解边看剩余空间
                        since[0] = 0;
                        long left = dir.getUsableSpace();
                        if (left > 0 && left < KEEP_FREE) low[0] = true;
                    }
                }
            };
            try {
                FileOps.deleteRecursive(dir);
                if (!dir.mkdirs() && !dir.isDirectory()) throw new Archives.FriendlyException(L.t("建不了文件夹：") + dir.getName());
                try (Archives.Engine e = Archives.open(f, name, k, pw)) {
                    e.only = it.path::equals;
                    e.extract(dir, p);
                }
                File out = Archives.resolve(dir, it.path);
                ui.post(() -> {
                    hideWorking();
                    if (isFinishing() || isDestroyed()) return;
                    if (out != null && out.isFile()) done.accept(out);
                    else toast(L.t("打不开这个文件"));
                });
            } catch (Archives.NeedPasswordException ne) {
                ui.post(() -> {
                    hideWorking();
                    askPassword(ne.wrong, () -> extractOne(it, done), null);
                });
            } catch (Throwable t) {
                FileOps.deleteRecursive(dir);
                final boolean wasLow = low[0];
                ui.post(() -> {
                    hideWorking();
                    if (wasLow) alert(L.t("手机空间不够"), L.t("手机存储空间不够了，清理一些再试。"));
                    else if (Archives.findCancel(t) != null) toast(L.t("已取消"));
                    else alert(L.t("打不开这个文件"), describe(t));
                });
            }
        });
    }

    static final int IMAGE_PREVIEW = 2048;

    static int sampleFor(int w, int h) {
        int s = 1;
        while (w / s > IMAGE_PREVIEW || h / s > IMAGE_PREVIEW) s *= 2;
        return s;
    }

    /** 读图片来预览。手机竖着拍的照片常常是横着存、另外记一笔「要转 90 度」，要照着转过来。打不开返回 null。 */
    private static Bitmap readImage(File f) {
        if (Build.VERSION.SDK_INT >= 28) {      // 这个会自己转好
            try {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f), (d, info, src) -> {
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    d.setTargetSampleSize(sampleFor(info.getSize().getWidth(), info.getSize().getHeight()));
                    d.setOnPartialImageListener(e -> true);      // 图片缺了一截，也显示有的部分
                });
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = sampleFor(o.outWidth, o.outHeight);
        o.inJustDecodeBounds = false;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
        int turn = 0;
        try {
            int how = new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0);
            if (how == ExifInterface.ORIENTATION_ROTATE_90) turn = 90;
            else if (how == ExifInterface.ORIENTATION_ROTATE_180) turn = 180;
            else if (how == ExifInterface.ORIENTATION_ROTATE_270) turn = 270;
        } catch (IOException | RuntimeException ignored) {      // 没记方向：照原样显示
        }
        if (b == null || turn == 0) return b;
        Matrix m = new Matrix();
        m.postRotate(turn);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    private void showImage(File f, String title) {
        Bitmap b = readImage(f);
        if (b == null) {
            toast(L.t("打不开这个文件"));
            return;
        }
        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xF5000000);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(b);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        TextView t = text(title, 13, 0xCCFFFFFF);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        t.setPadding(px(18), px(36), px(18), px(12));
        box.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        box.setOnClickListener(v -> d.dismiss());
        d.setContentView(box);
        d.show();
    }

    static final int TEXT_PREVIEW = 256 * 1024;

    private void showText(File f, String title) {
        byte[] buf = new byte[TEXT_PREVIEW];
        int n = 0;
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            int r;
            while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
        } catch (IOException e) {
            toast(L.t("读不到这个文件"));
            return;
        }
        boolean more = f.length() > n;
        String s = decodeText(buf, n, more);
        if (more) s += "\n\n" + L.t("……（只显示前 256 KB）");
        ScrollView sv = new ScrollView(this);
        TextView tv = text(s, 13, INK);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setPadding(px(22), px(8), px(22), px(8));
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton(L.t("好"), null)
                .show();
    }

    /** 先当 UTF-8，不对就当 GBK（Windows 中文记事本存的）。 */
    static String decodeText(byte[] b, int n, boolean cut) {
        int start = n >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF ? 3 : 0;
        int end = n;
        if (cut) {   // 截断处可能切在半个字上
            int k = end;
            while (k > start && end - k < 4 && (b[k - 1] & 0xC0) == 0x80) k--;
            if (k > start && (b[k - 1] & 0xC0) == 0xC0) end = k - 1;
        }
        try {
            return java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(b, start, end - start)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            return new String(b, 0, n, java.nio.charset.Charset.forName("GBK"));
        }
    }

    private Uri uriFor(File f) {
        return FileProvider.getUriForFile(this, getPackageName() + ".files", f);
    }

    private static String mimeOf(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        String mime = null;
        if (dot >= 0) mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.substring(dot + 1).toLowerCase(Locale.ROOT));
        return mime == null ? "*/*" : mime;
    }

    private void openExternal(File f) {
        if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
            installApk(f);
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uriFor(f), mimeOf(f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            toast(L.t("手机上没有能打开这种文件的应用"));
        } catch (Exception e) {
            toast(L.t("打不开：") + e.getMessage());
        }
    }

    /** 交给系统安装器（安装前系统还会再问你一次）。 */
    private void installApk(File f) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle(L.t("允许启封安装应用"))
                    .setMessage(L.t("要在启封里点安装包直接安装，需要在系统设置里打开「允许安装未知应用」。\n\n打开后回来再点一次「") + f.getName() + L.t("」就行。只安装你信得过的安装包。"))
                    .setPositiveButton(L.t("去设置"), (d, w) -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            toast(L.t("请在系统设置 → 应用 → 启封里打开「安装未知应用」"));
                        }
                    })
                    .setNegativeButton(L.t("取消"), null)
                    .show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uriFor(f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            toast(L.t("打不开系统安装器：") + e.getMessage());
        }
    }

    private void shareFile(File f) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mimeOf(f));
            i.putExtra(Intent.EXTRA_STREAM, uriFor(f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, L.t("分享到")));
        } catch (Exception e) {
            toast(L.t("分享失败：") + e.getMessage());
        }
    }

    // ================= 进度遮罩 =================

    private void showWorking(String title, boolean cancellable) {
        hideWorking();
        closeMenuNow();
        hideKeyboard();
        busy = true;
        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x99000000);
        overlay.setClickable(true);
        LinearLayout card = vertical();
        card.setBackground(round(SHEET, 20, fg(0x24)));
        card.setPadding(px(22), px(20), px(22), px(18));
        card.setElevation(px(8));
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        ovTitle = serif(title, 18, INK);
        titleRow.addView(ovTitle, new LinearLayout.LayoutParams(0, -2, 1));
        View ke = mascotOn() ? Mascot.working(this, dp) : null;
        if (ke != null) titleRow.addView(ke);
        card.addView(titleRow);

        ovBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ovBar.setIndeterminate(true);
        ovBar.setMax(1000);
        ovBar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        ovBar.setProgressBackgroundTintList(ColorStateList.valueOf(fg(0x33)));
        ovBar.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        card.addView(ovBar, margins(-1, -2, 0, 14, 0, 0));

        ovPercent = text("", 13, INK);
        card.addView(ovPercent, margins(-1, -2, 0, 6, 0, 0));
        ovDetail = text("", 12, MUTED);
        ovDetail.setSingleLine(true);
        ovDetail.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        card.addView(ovDetail, margins(-1, -2, 0, 2, 0, 0));

        if (cancellable) {
            ovCancel = button(L.t("取消"), false);
            ovCancel.setOnClickListener(v -> cancelWork());
            card.addView(ovCancel, margins(-1, px(46), 0, 16, 0, 0));
            ui.postDelayed(keepAliveLater, 1000);    // 一秒内能干完的小活，不打扰通知栏
            ui.postDelayed(askNotifyLater, 3000);
        } else {
            ovCancel = null;
        }

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        lp.leftMargin = lp.rightMargin = px(28);
        overlay.addView(card, lp);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private void cancelWork() {
        cancel = true;
        if (ovCancel == null) return;
        ovCancel.setText(L.t("正在取消…"));
        ovCancel.setEnabled(false);
    }

    /** 请系统在切出去、锁屏时也别停。 */
    private void keepAlive() {
        ui.removeCallbacks(keepAliveLater);
        if (keptAlive || !busy || overlay == null) return;
        keptAlive = true;
        notifiedAt = 0;
        WorkService.start(this, ovTitle.getText().toString(), this::cancelWork);
    }

    /** 安卓 13 起，显示通知要用户同意。活干得久才问，而且只问一次；不同意也照样在后台解压，只是看不到进度。 */
    private void askNotify() {
        if (Build.VERSION.SDK_INT < 33 || !busy || !resumed || prefs.getBoolean("askedNotify", false)) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        prefs.edit().putBoolean("askedNotify", true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
    }

    private void updateWorking(long done, long total, int files, String name) {
        if (overlay == null) return;
        long now = SystemClock.uptimeMillis();
        if (keptAlive && now - notifiedAt >= 1000) {     // 通知栏一秒更新一次就够，省电
            notifiedAt = now;
            WorkService.update(this, ovTitle.getText().toString(), total > 0 ? (int) Math.min(1000, done * 1000 / total) : -1,
                    total > 0 ? fmtSize(done) + " / " + fmtSize(total) : fmtSize(done));
        }
        if (total > 0) {
            ovBar.setIndeterminate(false);
            int pm = (int) Math.min(1000, done * 1000 / total);
            ovBar.setProgress(pm);
            ovPercent.setText((pm / 10) + "%  ·  " + fmtSize(done) + " / " + fmtSize(total));
        } else {
            ovPercent.setText(ovVerb + " " + files + L.t(" 个文件 · ") + fmtSize(done));
        }
        ovDetail.setText(name);
    }

    private void hideWorking() {
        if (overlay != null) root.removeView(overlay);
        overlay = null;
        busy = false;
        ui.removeCallbacks(keepAliveLater);
        ui.removeCallbacks(askNotifyLater);
        if (keptAlive) {
            keptAlive = false;
            WorkService.stop(this);
            if (!resumed && !cancel && !isDestroyed()) WorkService.done(this);   // 人不在，留个通知
        }
    }

    // ================= 列表（首页、压缩包内容） =================

    static final class Row {
        final String icon, title, sub, right;
        final Object tag;

        Row(String icon, String title, String sub, String right, Object tag) {
            this.icon = icon;
            this.title = title;
            this.sub = sub;
            this.right = right;
            this.tag = tag;
        }
    }

    private static final class Holder {
        TextView icon, title, sub, right;
    }

    private ListView list(List<Row> rows, Consumer<Row> onClick, Consumer<Row> onLong) {
        return list(rows, onClick, onLong, null);
    }

    /** checked 返回 null 表示这一行不显示勾选框。 */
    private ListView list(List<Row> rows, Consumer<Row> onClick, Consumer<Row> onLong,
                          java.util.function.Function<Row, Boolean> checked) {
        ListView lv = new ListView(this);
        lv.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() {
                return rows.size();
            }

            @Override
            public Object getItem(int i) {
                return rows.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                if (v == null) v = makeRowView();
                Holder h = (Holder) v.getTag();
                Row r = rows.get(i);
                Boolean on = checked == null ? null : checked.apply(r);
                if (on == null) {
                    h.icon.setText(r.icon);
                    h.icon.setTextColor(INK);
                } else {
                    h.icon.setText(on ? "✓" : "○");
                    h.icon.setTextColor(on ? ACCENT : MUTED);
                }
                h.title.setText(r.title);
                h.sub.setText(r.sub);
                h.sub.setVisibility(TextUtils.isEmpty(r.sub) ? View.GONE : View.VISIBLE);
                h.right.setText(r.right);
                return v;
            }
        });
        lv.setDivider(new ColorDrawable(LINE));
        lv.setDividerHeight(1);
        lv.setBackground(glass(16));
        lv.setClipToOutline(true);
        lv.setSelector(new ColorDrawable(Color.TRANSPARENT));
        lv.setFastScrollEnabled(rows.size() > 80);
        if (onClick != null) {
            lv.setOnItemClickListener((p, v, pos, id) -> onClick.accept(rows.get(pos)));
        }
        if (onLong != null) {
            lv.setOnItemLongClickListener((p, v, pos, id) -> {
                onLong.accept(rows.get(pos));
                return true;
            });
        }
        return lv;
    }

    private View makeRowView() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(14), px(12), px(16), px(12));
        row.setMinimumHeight(px(58));
        row.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT), fg(0x14)));
        Holder h = new Holder();
        h.icon = text("", 22, INK);
        h.icon.setGravity(Gravity.CENTER);
        row.addView(h.icon, new LinearLayout.LayoutParams(px(40), -2));
        LinearLayout mid = vertical();
        h.title = text("", 15, INK);
        h.title.setSingleLine(true);
        h.title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        h.sub = text("", 12, MUTED);
        h.sub.setSingleLine(true);
        h.sub.setEllipsize(TextUtils.TruncateAt.START);
        mid.addView(h.title);
        mid.addView(h.sub, margins(-1, -2, 0, 2, 0, 0));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, -2, 1);
        mlp.leftMargin = px(8);
        row.addView(mid, mlp);
        h.right = text("", 12, MUTED);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, -2);
        rlp.leftMargin = px(10);
        row.addView(h.right, rlp);
        row.setClickable(false);
        row.setDuplicateParentStateEnabled(false);
        row.setTag(h);
        return row;
    }

    // ================= 小部件 =================

    private void setScreen(View v) {
        content.removeAllViews();
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    /** 左上角的返回：一颗圆的玻璃按钮。 */
    private View glassBack(Runnable click) {
        ImageView b = icon(R.drawable.ic_chevron_left, INK, 40);
        b.setPadding(px(9), px(9), px(10), px(9));      // 箭头往左偏一点点，看着才在正中间
        b.setBackground(ripple(glass(20), fg(0x22)));
        b.setClickable(true);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private View topBar(String title, String sub) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(6), px(8), px(16), px(8));
        bar.addView(glassBack(this::handleBack), margins(px(40), px(40), 10, 4, 0, 4));
        LinearLayout col = vertical();
        TextView t = serif(title == null ? "" : title, 20, INK);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        col.addView(t);
        if (sub != null) {
            TextView s = text(sub, 12, MUTED);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.START);
            col.addView(s);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = px(12);
        bar.addView(col, lp);
        return bar;
    }

    /** 苹果风格的大标题。 */
    private TextView largeTitle(String s) {
        TextView t = text(s, 30, INK);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setLetterSpacing(-0.01f);
        return t;
    }

    private TextView sectionLabel(String s) {
        TextView t = text(s, 13, MUTED);
        t.setPadding(px(14), 0, 0, px(6));
        return t;
    }

    private View divider(int leftDp) {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, px(0.6f)));
        lp.leftMargin = px(leftDp);
        v.setLayoutParams(lp);
        return v;
    }

    private ImageView icon(int res, int color, int sizeDp) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(px(sizeDp), px(sizeDp)));
        return v;
    }

    /** 设置里那种彩色圆角小方块图标。 */
    private View badge(int res, int color, int sizeDp) {
        ImageView v = icon(res, 0xFFFFFFFF, sizeDp);
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = Math.round(sizeDp * 0.2f);
        v.setPadding(px(pad), px(pad), px(pad), px(pad));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{lighten(color), color});
        g.setCornerRadius(px(sizeDp * 0.28f));
        v.setBackground(g);
        return v;
    }

    private static int lighten(int c) {
        int r = Math.min(255, ((c >> 16) & 0xFF) + 28), g = Math.min(255, ((c >> 8) & 0xFF) + 28), b = Math.min(255, (c & 0xFF) + 28);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private ImageView iconButton(int res, View.OnClickListener l) {
        ImageView v = icon(res, ACCENT, 44);
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setPadding(px(11), px(11), px(11), px(11));
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(Color.TRANSPARENT);
        v.setBackground(ripple(oval, fg(0x22)));
        v.setClickable(true);
        v.setOnClickListener(l);
        return v;
    }

    private TextView navText(String s, boolean bold, View.OnClickListener l) {
        TextView t = text(s, 16, ACCENT);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(px(4), px(8), px(4), px(8));
        t.setClickable(true);
        t.setOnClickListener(l);
        return t;
    }

    private EditText field(String hint, boolean secret) {
        EditText et = new EditText(this);
        et.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT);
        et.setHint(hint);
        et.setSingleLine(true);
        return et;
    }

    private void showWithKeyboard(AlertDialog d, EditText et) {
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        d.show();
        et.requestFocus();
    }

    private void hideKeyboard() {
        View f = getCurrentFocus();
        InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (f != null && im != null) im.hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    private TextView serif(String s, float sp, int color) {
        TextView t = text(s, sp, color);
        t.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        return t;
    }

    private TextView button(String s, boolean primary) {
        TextView t = text(s, 16, primary ? ON_ACCENT : INK);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        Drawable bg = primary ? round(ACCENT, 14, 0) : glass(14);
        t.setBackground(ripple(bg, primary ? fg(0x33) : fg(0x1A)));
        t.setClickable(true);
        return t;
    }

    private GradientDrawable round(int color, float rDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(rDp * dp);
        if (stroke != 0) g.setStroke(Math.max(1, Math.round(dp)), stroke);
        return g;
    }

    /**
     * 轻量"玻璃"卡片：半透明白色渐变 + 细亮边。
     * 不用实时模糊，透出后面的光晕，和普通背景一样省电。
     */
    private Drawable glass(float rDp) {
        return DARK ? new GlassDrawable(rDp * dp, Math.max(1f, dp), 0x1FFFFFFF, 0x0AFFFFFF)
                : new GlassDrawable(rDp * dp, Math.max(1f, dp), 0xF2FFFFFF, 0xD9FFFFFF);
    }

    /** 按下去轻轻缩小一点，松手弹回来（苹果那种按压手感）。 */
    private void pressable(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(110).setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new OvershootInterpolator(2f)).start();
                    break;
            }
            return false;
        });
    }

    /** 深色底 + 两团静态柔光，玻璃卡片放在上面才有通透感。 */
    private Drawable backdrop() {
        GradientDrawable base = new GradientDrawable();
        base.setColor(BG);
        return new LayerDrawable(new Drawable[]{
                base,
                radial(0.95f, 0.02f, 380, DARK ? 0x55D97757 : 0x33D97757),
                radial(0.05f, 0.80f, 340, 0x22C9A882)});
    }

    private GradientDrawable radial(float cx, float cy, float rDp, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{color, color & 0x00FFFFFF});
        g.setGradientCenter(cx, cy);
        g.setGradientRadius(rDp * dp);
        return g;
    }

    private static RippleDrawable ripple(Drawable bg, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), bg, null);
    }

    private LinearLayout.LayoutParams margins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(px(l), px(t), px(r), px(b));
        return lp;
    }

    private LinearLayout.LayoutParams margins(int w, int h, int l, int t, int r, int b, float weight) {
        LinearLayout.LayoutParams lp = margins(w, h, l, t, r, b);
        lp.weight = weight;
        return lp;
    }

    private int px(float d) {
        return Math.round(d * dp);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void alert(String title, String msg) {
        if (isFinishing() || isDestroyed()) return;      // 启封已经被划掉了，再弹窗会闪退
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton(L.t("好"), null).show();
    }

    // ================= 文件工具 =================

    @SuppressWarnings("deprecation")
    private static File outputRoot() {
        return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "启封");   // 文件夹名，不翻译
    }

    @SuppressWarnings("deprecation")
    private static String displayPath(File f) {
        String p = f.getAbsolutePath();
        String ext = Environment.getExternalStorageDirectory().getAbsolutePath();
        if (p.equals(ext)) return L.t("内部存储");
        if (p.startsWith(ext + "/")) return L.t("内部存储/") + p.substring(ext.length() + 1);
        return p;
    }

    private List<File> listOutputDirs() {
        List<File> out = new ArrayList<>();
        File[] fs = outputRoot().listFiles();
        if (fs != null) for (File f : fs) if (f.isDirectory() && !f.getName().startsWith(".")) out.add(f);
        out.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return out;
    }

    static File uniqueDir(File parent, String name) {
        File f = new File(parent, name);
        for (int i = 2; f.exists(); i++) f = new File(parent, name + " (" + i + ")");
        return f;
    }

    private static int childCount(File d) {
        String[] s = d.list();
        return s == null ? 0 : s.length;
    }

    private static void deleteRecursive(File f) {
        FileOps.deleteRecursive(f);
    }

    private void cleanCache() {
        File[] fs = getCacheDir().listFiles();
        if (fs != null) for (File f : fs) if (f.getName().startsWith("in_")) FileOps.deleteRecursive(f);
    }

    static String fmtDate(long t) {
        Calendar now = Calendar.getInstance(), c = Calendar.getInstance();
        c.setTimeInMillis(t);
        if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR)) {
            if (now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) {
                return L.t("今天 ") + new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(t));
            }
            if (now.get(Calendar.DAY_OF_YEAR) - 1 == c.get(Calendar.DAY_OF_YEAR)) {
                return L.t("昨天 ") + new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(t));
            }
            return new SimpleDateFormat(L.t("M月d日 HH:mm"), L.locale()).format(new Date(t));
        }
        return new SimpleDateFormat("yyyy/M/d", Locale.CHINA).format(new Date(t));
    }

    static String fmtSize(long b) {
        if (b < 1024) return b + " B";
        double k = b / 1024.0;
        if (k < 1024) return String.format(Locale.ROOT, "%.0f KB", k);
        double m = k / 1024.0;
        if (m < 1024) return String.format(Locale.ROOT, m < 10 ? "%.1f MB" : "%.0f MB", m);
        return String.format(Locale.ROOT, "%.2f GB", m / 1024.0);
    }

    static String iconFor(String name, boolean dir) {
        if (dir) return "📁";
        String n = name.toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        String e = dot >= 0 ? n.substring(dot + 1) : "";
        switch (e) {
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp": case "heic": case "heif":
                return "🖼️";
            case "mp4": case "mkv": case "avi": case "mov": case "3gp": case "webm": case "flv": case "wmv":
                return "🎬";
            case "mp3": case "wav": case "flac": case "aac": case "m4a": case "ogg": case "amr": case "wma":
                return "🎵";
            case "zip": case "7z": case "rar": case "tar": case "gz": case "tgz": case "bz2": case "xz":
                return "📦";
            case "apk":
                return "🤖";
            case "xls": case "xlsx": case "csv":
                return "📊";
            case "ppt": case "pptx":
                return "📽️";
            case "txt": case "md": case "log":
                return "📝";
            default:
                return "📄";
        }
    }

    /** 打开、解压压缩包出错时的说明。 */
    static String describe(Throwable t) {
        if (t instanceof Archives.FriendlyException) return t.getMessage();
        if (t instanceof OutOfMemoryError || Archives.isMemoryLimit(t)) {
            return L.t("手机内存不够，解不开这个压缩包（它可能用了特别大的压缩字典）。");
        }
        if (Archives.isNoSpace(t)) return L.t("手机存储空间不够了，清理一些再试。");
        for (Throwable c = t; c != null; c = c.getCause()) {
            String m = c.getMessage();
            if (m != null && (m.contains("EACCES") || m.contains("Permission denied"))) {
                return L.t("没有权限写入文件夹。");
            }
            // 往手机里写文件时出的错，不是压缩包坏了：别让人白白重新下载
            if (c instanceof java.io.FileNotFoundException
                    || m != null && (m.contains("failed: E") || m.startsWith(L.t("无法创建文件夹：")))) {
                return describeOp(t);
            }
        }
        return L.t("压缩包可能没下载完，或者已经损坏，请重新下载再试。\n如果还是不行，可能是启封不支持这种格式。");
    }

    /** 压缩、复制、移动出错时的说明。 */
    static String describeOp(Throwable t) {
        if (t instanceof Archives.FriendlyException) return t.getMessage();
        if (Archives.isNoSpace(t)) return L.t("手机存储空间不够了，清理一些再试。");
        for (Throwable c = t; c != null; c = c.getCause()) {
            String m = c.getMessage();
            if (m == null) continue;
            if (m.contains("EACCES") || m.contains("Permission denied") || m.contains("EPERM")) {
                return L.t("没有权限操作这个文件夹。\n如果还没开启「所有文件访问权限」，先去开启再试。");
            }
            if (m.codePoints().anyMatch(cp -> cp >= 0x4E00 && cp <= 0x9FFF)) return m;   // 我们自己写的中文提示
        }
        return L.t("出错了：") + t.getClass().getSimpleName() + (t.getMessage() != null ? L.t("：") + t.getMessage() : "");
    }
}

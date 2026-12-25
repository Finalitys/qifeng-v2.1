package com.jieyahe.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * 解压、压缩、复制大文件时切出去也不断：告诉系统「正在干活，先别关」，并在通知栏显示进度。
 * 真正的活还在 MainActivity 里干，这里只负责保活和通知；干完马上停，平时不在后台。
 * 通知里不写文件名（锁屏上别人也看得到）。
 */
public final class WorkService extends Service {

    private static final String CHANNEL = "work";
    private static final int ID_WORK = 1, ID_DONE = 2;
    private static final String ACTION_CANCEL = "com.jieyahe.app.CANCEL_WORK";
    private static final long MAX_AWAKE = 6L * 3600 * 1000;

    private static boolean running;          // 下面这些都只在主线程用
    private static String title = "";
    private static Runnable onCancel;

    private PowerManager.WakeLock lock;

    /** 只能在 App 还看得见的时候叫（系统不许从后台启动）。 */
    static void start(Context c, String what, Runnable cancel) {
        title = what;
        onCancel = cancel;
        try {
            c.startService(new Intent(c, WorkService.class));
        } catch (RuntimeException ignored) {
            // 系统不让启动：活照常干，只是切出去后可能被系统停掉
        }
    }

    static void stop(Context c) {
        onCancel = null;
        c.stopService(new Intent(c, WorkService.class));
    }

    /** permille：0~1000，-1 表示不知道总共多大。 */
    static void update(Context c, String what, int permille, String text) {
        title = what;
        if (!running) return;
        manager(c).notify(ID_WORK, progress(c, permille, text));
    }

    static void done(Context c) {
        channel(c);
        manager(c).notify(ID_DONE, base(c)
                .setContentTitle(L.t("启封忙完了"))
                .setContentText(L.t("点开看看结果"))
                .setAutoCancel(true)
                .build());
    }

    static void clearDone(Context c) {
        manager(c).cancel(ID_DONE);
    }

    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        if (in != null && ACTION_CANCEL.equals(in.getAction())) {
            if (onCancel != null) onCancel.run();
            if (!running) stopSelf();
            return START_NOT_STICKY;
        }
        if (onCancel == null) {      // 活已经干完了
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            channel(this);
            Notification n = progress(this, -1, null);
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID_WORK, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(ID_WORK, n);
            running = true;
        } catch (RuntimeException e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (lock == null) {          // 锁屏后也接着干；干完就放开，不多耗电
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qifeng:work");
            lock.acquire(MAX_AWAKE);
        }
        return START_NOT_STICKY;
    }

    /** 安卓 15 起，这类后台任务一天最多 6 小时，到点必须停。 */
    @Override
    public void onTimeout(int startId, int type) {
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (lock != null && lock.isHeld()) lock.release();
        lock = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent in) {
        return null;
    }

    private static NotificationManager manager(Context c) {
        return (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
    }

    private static void channel(Context c) {
        NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("解压进度"), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        manager(c).createNotificationChannel(ch);
    }

    private static Notification.Builder base(Context c) {
        Intent open = new Intent(c, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_unzip)
                .setColor(0xFFD97757)
                .setContentIntent(PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE));
    }

    private static Notification progress(Context c, int permille, String text) {
        PendingIntent stop = PendingIntent.getService(c, 0,
                new Intent(c, WorkService.class).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE);
        return base(c)
                .setContentTitle(title)
                .setContentText(text)
                .setProgress(1000, Math.max(0, permille), permille < 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, L.t("取消"), stop).build())
                .build();
    }
}

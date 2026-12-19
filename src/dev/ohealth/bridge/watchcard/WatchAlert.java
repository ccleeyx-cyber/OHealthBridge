package dev.ohealth.bridge.watchcard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

/** Phone-side alerts for watch battery and Bluetooth availability. */
public final class WatchAlert {
    private static final String PREFS = "ohealth_watch_alerts";
    private static final String CHANNEL = "ohealth_watch_alerts";
    private static final long LOW_ALERT_INTERVAL_MS = 6L * 60L * 60L * 1000L;

    private WatchAlert() {
    }

    public static void onHeartbeat(Context context, WatchState.BatterySnapshot snapshot,
                                   boolean online) {
        if (context == null || snapshot == null) return;
        try {
            Context app = context.getApplicationContext();
            if (app == null) app = context;
            android.content.SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            boolean wasOnline = prefs.getBoolean("online", false);
            long now = System.currentTimeMillis();
            if (online && snapshot.percent >= 0 && snapshot.percent <= 15
                    && now - prefs.getLong("low_at", 0L) >= LOW_ALERT_INTERVAL_MS) {
                notify(app, "手表电量较低", "当前电量 " + snapshot.percent + "%");
                prefs.edit().putLong("low_at", now).apply();
            }
            if (!online && wasOnline && !prefs.getBoolean("disconnect_sent", false)) {
                notify(app, "手表已断开", "请检查蓝牙连接或打开 OPPO 健康");
                prefs.edit().putBoolean("disconnect_sent", true).apply();
            } else if (online) {
                prefs.edit().putBoolean("disconnect_sent", false).apply();
            }
            prefs.edit().putBoolean("online", online).apply();
        } catch (Throwable ignored) {
        }
    }

    private static void notify(Context context, String title, String text) {
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "手表状态提醒", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, CHANNEL)
                : new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true);
        manager.notify(title.hashCode(), builder.build());
    }
}

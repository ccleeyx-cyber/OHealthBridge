package dev.ohealth.bridge.alarm;

import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.util.HashSet;
import java.util.Set;

import dev.ohealth.bridge.Config;
import dev.ohealth.bridge.Targets;
import dev.ohealth.bridge.Xp;
import dev.ohealth.bridge.util.Diag;

/** Forwards opted-in calendar/reminder notifications as ordinary watch notifications. */
public final class ReminderBridge {
    private static final Set<String> ACTIVE = new HashSet<String>();
    private static final Object LOCK = new Object();

    private ReminderBridge() {
    }

    public static void onPosted(Context context, Object sbnObj) {
        if (!Config.get().reminderSync) return;
        try {
            StatusBarNotification sbn = (StatusBarNotification) sbnObj;
            Notification n = sbn.getNotification();
            if (!isReminder(n)) return;
            String key = sbn.getKey();
            synchronized (LOCK) {
                if (!ACTIVE.add(key)) return;
            }
            send(context, sbn, n, false);
            Diag.record("reminder_forward", "posted " + key + " @" + System.currentTimeMillis());
        } catch (Throwable t) {
            Diag.record("reminder_forward", "failed " + t.getClass().getSimpleName());
        }
    }

    public static void onRemoved(Context context, Object sbnObj) {
        if (!Config.get().reminderSync) return;
        try {
            StatusBarNotification sbn = (StatusBarNotification) sbnObj;
            String key = sbn.getKey();
            synchronized (LOCK) {
                if (!ACTIVE.remove(key)) return;
            }
            send(context, sbn, sbn.getNotification(), true);
        } catch (Throwable ignored) {
        }
    }

    private static boolean isReminder(Notification n) {
        return n != null && (Notification.CATEGORY_EVENT.equals(n.category)
                || Notification.CATEGORY_REMINDER.equals(n.category));
    }

    private static void send(Context context, StatusBarNotification sbn,
                             Notification n, boolean removed) throws Exception {
        Class<?> proto = Xp.findClass("com.heytap.health.watch.notification.ParsedNotificationProto");
        Object builder = Xp.callStaticMethod(proto, "newBuilder");
        long now = System.currentTimeMillis();
        String title = text(n, Notification.EXTRA_TITLE, "提醒");
        String body = text(n, Notification.EXTRA_TEXT, "");
        Xp.callMethod(builder, "setPackageName", sbn.getPackageName());
        Xp.callMethod(builder, "setAppName", sbn.getPackageName());
        Xp.callMethod(builder, "setTitle", title);
        Xp.callMethod(builder, "setText", body);
        Xp.callMethod(builder, "setKey", "ohealthbridge.reminder." + sbn.getKey());
        Xp.callMethod(builder, "setId", sbn.getId());
        Xp.callMethod(builder, "setPostTimeMillis", now);
        Xp.callMethod(builder, "setWhenTimeMillis", n.when > 0 ? n.when : now);
        Xp.callMethod(builder, "setIsInterruptible", true);
        if (removed) {
            try {
                Xp.findMethodExact(builder.getClass(), "setIsRemoved", boolean.class);
            } catch (Throwable unavailable) {
                return;
            }
            Xp.callMethod(builder, "setIsRemoved", true);
        }
        Object message = Xp.callMethod(builder, "build");
        byte[] data = (byte[]) Xp.callMethod(message, "toByteArray");
        Class<?> eventClass = Xp.findClass("com.oplus.wearable.linkservice.sdk.common.MessageEvent");
        Object event = eventClass.getConstructor(int.class, int.class, byte[].class)
                .newInstance(2, 200, data);
        Xp.callMethod(event, "setEncryptOption", 2);
        if (!Targets.sendMessageToWatch(event)) throw new IllegalStateException("transport unavailable");
    }

    private static String text(Notification n, String key, String fallback) {
        try {
            Bundle extras = n.extras;
            CharSequence value = extras == null ? null : extras.getCharSequence(key);
            return value == null || value.length() == 0 ? fallback : value.toString();
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}

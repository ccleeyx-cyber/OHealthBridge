package dev.ohealth.bridge.alarm;

import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.ohealth.bridge.Config;
import dev.ohealth.bridge.Targets;
import dev.ohealth.bridge.Xp;
import dev.ohealth.bridge.util.CustomRuleSet;
import dev.ohealth.bridge.util.Diag;

/** User-defined ordinary notification forwarding, independent of alarm/fluid routing. */
public final class CustomNotificationBridge {
    private static final Object LOCK = new Object();
    private static final Map<String, Entry> ACTIVE = new HashMap<String, Entry>();

    private CustomNotificationBridge() {
    }

    public static void onPosted(Context context, Object sbnObj) {
        if (context == null || !Config.get().enabled) return;
        try {
            StatusBarNotification sbn = (StatusBarNotification) sbnObj;
            Notification n = sbn == null ? null : sbn.getNotification();
            if (sbn == null || n == null) return;
            String title = text(n, Notification.EXTRA_TITLE);
            String body = text(n, Notification.EXTRA_TEXT);
            if (body.isEmpty()) body = text(n, Notification.EXTRA_BIG_TEXT);
            CustomRuleSet.Rule rule = match(sbn.getPackageName(), title, body);
            if (rule == null) return;
            title = CustomRuleSet.mask(title, rule.privacy);
            body = CustomRuleSet.mask(body, rule.privacy);
            if (title.isEmpty() && body.isEmpty()) return;
            String key = sbn.getKey();
            int fingerprint = java.util.Objects.hash(title, body, sbn.getId(), n.when);
            synchronized (LOCK) {
                Entry previous = ACTIVE.get(key);
                if (previous != null && previous.fingerprint == fingerprint) return;
                ACTIVE.put(key, new Entry(fingerprint, title, body));
            }
            if (!send(sbn, n, title, body, false)) {
                synchronized (LOCK) { ACTIVE.remove(key); }
            } else {
                Diag.record("custom_notification", "posted " + key);
            }
        } catch (Throwable t) {
            Diag.record("custom_notification", "post failed " + t.getClass().getSimpleName());
        }
    }

    public static void onRemoved(Object sbnObj) {
        try {
            StatusBarNotification sbn = (StatusBarNotification) sbnObj;
            if (sbn == null) return;
            String key = sbn.getKey();
            Entry entry;
            synchronized (LOCK) { entry = ACTIVE.remove(key); }
            if (entry == null) return;
            Notification n = sbn.getNotification();
            if (n != null) {
                send(sbn, n, entry.title, entry.body, true);
            }
        } catch (Throwable t) {
            Diag.record("custom_notification", "remove failed " + t.getClass().getSimpleName());
        }
    }

    private static CustomRuleSet.Rule match(String pkg, String title, String body) {
        List<CustomRuleSet.Rule> rules = CustomRuleSet.parse(
                CustomRuleSet.cleanXml(Config.get().customNotificationRules));
        for (CustomRuleSet.Rule rule : rules) {
            if (rule.matches(pkg, title, body)) return rule;
        }
        return null;
    }

    private static boolean send(StatusBarNotification sbn, Notification n, String title,
                                String body, boolean removed) throws Exception {
        Class<?> proto = Xp.findClass("com.heytap.health.watch.notification.ParsedNotificationProto");
        Object builder = Xp.callStaticMethod(proto, "newBuilder");
        long now = System.currentTimeMillis();
        Xp.callMethod(builder, "setPackageName", sbn.getPackageName());
        Xp.callMethod(builder, "setAppName", sbn.getPackageName());
        Xp.callMethod(builder, "setTitle", title);
        Xp.callMethod(builder, "setText", body);
        Xp.callMethod(builder, "setKey", "ohealthbridge.custom." + sbn.getKey());
        Xp.callMethod(builder, "setId", sbn.getId());
        Xp.callMethod(builder, "setPostTimeMillis", now);
        Xp.callMethod(builder, "setWhenTimeMillis", n.when > 0 ? n.when : now);
        Xp.callMethod(builder, "setIsInterruptible", true);
        if (removed) {
            try {
                Xp.findMethodExact(builder.getClass(), "setIsRemoved", boolean.class);
            } catch (Throwable unavailable) {
                return false;
            }
            Xp.callMethod(builder, "setIsRemoved", true);
        }
        Object message = Xp.callMethod(builder, "build");
        byte[] data = (byte[]) Xp.callMethod(message, "toByteArray");
        Class<?> eventClass = Xp.findClass("com.oplus.wearable.linkservice.sdk.common.MessageEvent");
        Object event = eventClass.getConstructor(int.class, int.class, byte[].class)
                .newInstance(2, 200, data);
        Xp.callMethod(event, "setEncryptOption", 2);
        return Targets.sendMessageToWatch(event);
    }

    private static String text(Notification n, String key) {
        Bundle extras = n == null ? null : n.extras;
        CharSequence value = extras == null ? null : extras.getCharSequence(key);
        return value == null ? "" : value.toString().trim();
    }

    private static final class Entry {
        final int fingerprint;
        final String title;
        final String body;

        Entry(int fingerprint, String title, String body) {
            this.fingerprint = fingerprint;
            this.title = title;
            this.body = body;
        }
    }
}

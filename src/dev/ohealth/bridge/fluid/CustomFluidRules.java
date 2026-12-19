package dev.ohealth.bridge.fluid;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.util.List;

import dev.ohealth.bridge.Config;
import dev.ohealth.bridge.util.CustomRuleSet;

/** User-defined notification rules for the generic fluid-cloud path. */
final class CustomFluidRules {
    private CustomFluidRules() {
    }

    static CustomRuleSet.Rule match(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return null;
        Notification n = sbn.getNotification();
        Bundle e = n.extras;
        String title = text(e, Notification.EXTRA_TITLE);
        String body = text(e, Notification.EXTRA_TEXT);
        if (body.isEmpty()) body = text(e, Notification.EXTRA_BIG_TEXT);
        List<CustomRuleSet.Rule> rules = CustomRuleSet.parse(
                CustomRuleSet.cleanXml(Config.get().customFluidRules));
        for (CustomRuleSet.Rule rule : rules) {
            if (rule.matches(sbn.getPackageName(), title, body)) return rule;
        }
        return null;
    }

    static String text(Bundle extras, String key) {
        if (extras == null) return "";
        CharSequence value = extras.getCharSequence(key);
        return value == null ? "" : value.toString().trim();
    }
}

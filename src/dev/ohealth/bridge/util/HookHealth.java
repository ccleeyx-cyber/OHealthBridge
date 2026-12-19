package dev.ohealth.bridge.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Isolates optional hooks so one broken feature cannot abort the rest of installation. */
public final class HookHealth {
    private static final int MAX_FAILURES = 3;
    private static final ConcurrentHashMap<String, AtomicInteger> FAILURES =
            new ConcurrentHashMap<String, AtomicInteger>();

    private HookHealth() {
    }

    public static boolean run(String feature, Runnable action) {
        if (feature == null || action == null || isDisabled(feature)) {
            return false;
        }
        try {
            action.run();
            Diag.record("hook_feature_" + feature, "ok@" + System.currentTimeMillis());
            return true;
        } catch (Throwable t) {
            AtomicInteger count = FAILURES.get(feature);
            if (count == null) {
                AtomicInteger fresh = new AtomicInteger();
                AtomicInteger previous = FAILURES.putIfAbsent(feature, fresh);
                count = previous == null ? fresh : previous;
            }
            int failures = count.incrementAndGet();
            Diag.record("hook_feature_" + feature,
                    "failed(" + failures + "):" + t.getClass().getSimpleName());
            if (failures >= MAX_FAILURES) {
                Diag.record("hook_feature_" + feature, "disabled_after_failures");
            }
            return false;
        }
    }

    public static boolean isDisabled(String feature) {
        AtomicInteger count = FAILURES.get(feature);
        return count != null && count.get() >= MAX_FAILURES;
    }
}

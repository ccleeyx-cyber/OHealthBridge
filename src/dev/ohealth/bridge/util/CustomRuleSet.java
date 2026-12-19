package dev.ohealth.bridge.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Small, dependency-free rule parser shared by custom fluid and notification bridges. */
public final class CustomRuleSet {
    private CustomRuleSet() {
    }

    public static List<Rule> parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<Rule> out = new ArrayList<>();
        String[] lines = raw.replace("\r", "").split("\n");
        for (String line : lines) {
            String text = line == null ? "" : line.trim();
            if (text.isEmpty() || text.startsWith("#")) continue;
            String[] parts = text.split("\\|", -1);
            if (parts.length < 5) continue;
            String pkg = parts[0].trim();
            String title = parts[1].trim();
            String body = parts[2].trim();
            String mode = parts[3].trim().toLowerCase(Locale.ROOT);
            String privacy = parts[4].trim().toLowerCase(Locale.ROOT);
            if (pkg.isEmpty() || mode.isEmpty()) continue;
            out.add(new Rule(pkg, title, body, mode, privacy));
        }
        return Collections.unmodifiableList(out);
    }

    public static String cleanXml(String raw) {
        if (raw == null) return "";
        return raw.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    public static String mask(String value, String privacy) {
        if (value == null) return "";
        if (!"mask".equals(privacy) && !"redact".equals(privacy)) return value;
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            out.append(Character.isDigit(c) ? '•' : c);
        }
        return out.toString();
    }

    public static final class Rule {
        public final String pkg;
        public final String titleContains;
        public final String bodyContains;
        public final String mode;
        public final String privacy;

        Rule(String pkg, String titleContains, String bodyContains, String mode, String privacy) {
            this.pkg = pkg;
            this.titleContains = titleContains;
            this.bodyContains = bodyContains;
            this.mode = mode;
            this.privacy = privacy;
        }

        public boolean matches(String packageName, String title, String body) {
            if (!("*".equals(pkg) || pkg.equals(packageName))) return false;
            return contains(title, titleContains) && contains(body, bodyContains);
        }

        private static boolean contains(String value, String needle) {
            return needle.isEmpty() || (value != null
                    && value.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT)));
        }
    }
}

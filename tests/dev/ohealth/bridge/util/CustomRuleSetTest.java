package dev.ohealth.bridge.util;

import java.util.List;

/** Desktop regression tests for custom rule parsing, matching, masking and XML recovery. */
public final class CustomRuleSetTest {
    private static int checks;

    private static void expect(boolean condition) {
        checks++;
        if (!condition) throw new AssertionError("check failed #" + checks);
    }

    public static void main(String[] args) {
        String raw = "# comment\n"
                + "com.example.app|订单||common|mask\n"
                + "*|验证码|登录|auto|redact\n"
                + "broken\n";
        List<CustomRuleSet.Rule> rules = CustomRuleSet.parse(raw);
        expect(rules.size() == 2);
        expect(rules.get(0).matches("com.example.app", "新订单", "金额 123"));
        expect(!rules.get(0).matches("com.other", "新订单", "金额 123"));
        expect(rules.get(1).matches("com.other", "验证码", "请登录"));
        expect(!rules.get(1).matches("com.other", "验证码", "已完成"));
        expect("订单 •••".equals(CustomRuleSet.mask("订单 123", "mask")));
        expect("订单 123".equals(CustomRuleSet.mask("订单 123", "none")));
        String encoded = "a&amp;b&lt;c&gt;d&quot;e&apos;f";
        expect("a&b<c>d\"e'f".equals(CustomRuleSet.cleanXml(encoded)));
        System.out.println("CustomRuleSetTest passed " + checks + " checks");
    }
}

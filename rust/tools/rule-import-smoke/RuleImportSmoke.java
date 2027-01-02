import com.haoze.diting.rule.RuleImportNative;

import java.nio.charset.StandardCharsets;

public final class RuleImportSmoke {
    private static int checks;

    public static void main(String[] args) {
        System.load(args.length > 0 ? args[0] : "diting_rule_import_core");
        RuleImportNative native_ = new RuleImportNative();

        byte[] missingPath = native_.call("{}".getBytes(StandardCharsets.UTF_8));
        check(missingPath != null, "missing dbPath returns an answer");
        check(new String(missingPath, StandardCharsets.UTF_8)
                .equals("{\"error\":\"missing dbPath\"}"), "missing dbPath error text");

        byte[] missingDb = native_.call(
                "{\"dbPath\":\"missing.db\",\"text\":\"\",\"source\":\"s\",\"staging\":\"st\"}"
                        .getBytes(StandardCharsets.UTF_8));
        check(missingDb != null && new String(missingDb, StandardCharsets.UTF_8)
                .startsWith("{\"error\":\""), "missing database returns an error answer");

        check(native_.call(null) == null, "null request is rejected");
        System.out.println("rule-import smoke ok: " + checks + " checks");
    }

    private static void check(boolean condition, String what) {
        checks++;
        if (!condition) {
            throw new AssertionError("rule-import smoke failed: " + what);
        }
    }
}

package com.haoze.diting.platform;

public final class NotificationNative {
    private static int checks;

    public static void main(String[] args) {
        System.load(args.length > 0 ? args[0] : "diting_notification_core");
        NotificationNative native_ = new NotificationNative();

        check(native_.statsItems("", false, true).equals("speed"), "legacy speed");
        check(native_.statsItems("", false, false).isEmpty(), "no legacy speed");
        check(
            native_.statsItems(" total, ,passed,total, speed ", true, true)
                .equals("total\npassed\nspeed"),
            "ordered and deduplicated"
        );
        check(native_.statsItems("", true, true).isEmpty(), "explicit empty");
        check(
            native_.statsItems("\u3000total\u00a0, total, passed", true, false)
                .equals("total\npassed"),
            "unicode trim and dedupe"
        );
        check(native_.statsItems(null, true, true) == null, "null raw");

        check(
            native_.runningText("  custom  ", "mode", "fallback").equals("  custom  "),
            "custom text"
        );
        check(native_.runningText("  ", "mode", "fallback").equals("mode"), "mode default");
        check(native_.runningText("", " ", "fallback").equals("fallback"), "fallback");
        check(
            native_.runningText("\u3000", "\u00a0", "fallback").equals("fallback"),
            "unicode blank fallback"
        );
        check(native_.runningText(null, "mode", "fallback") == null, "null custom");

        String line = native_.compose(
            "total\nspeed\npassed",
            "{\"total\":\"Requests\"}",
            1_234,
            7,
            3,
            1,
            2,
            4,
            true,
            1_572_864,
            524_288
        );
        check(
            line.equals("Requests 1,234  ·  ↑ 1.5 MB/s  ↓ 512 KB/s  ·  通过 7"),
            "composed line"
        );
        check(
            native_.compose("passed", "{\"passed\":\"  \"}", 0, 7, 0, 0, 0, 0, false, 0, 0)
                .equals("通过 7"),
            "blank label falls back"
        );
        check(
            native_.compose("cached", "not json", 0, 0, 0, 0, 2, 0, false, 0, 0)
                .equals("缓存命中 2"),
            "malformed labels"
        );
        check(
            native_.compose("speed", "", 0, 0, 0, 0, 0, 0, false, 1, 1) == null,
            "no monitor"
        );
        check(
            native_.compose("unknown", "", 0, 0, 0, 0, 0, 0, true, 0, 0) == null,
            "unknown item"
        );
        check(
            native_.compose(
                "total\nfailed", "{\"total\":123,\"failed\":null}",
                1_234, 0, 0, 1, 0, 0, false, 0, 0
            ).equals("123 1,234  ·  失败 1"),
            "non-string labels"
        );
        check(
            native_.compose(
                "speed", "", 0, 0, 0, 0, 0, 0, true, 1_048_575, 1_048_576
            ).equals("↑ 1024 KB/s  ↓ 1.0 MB/s"),
            "rate units"
        );
        check(
            native_.compose(null, "{}", 0, 0, 0, 0, 0, 0, false, 0, 0) == null,
            "null items"
        );
        check(
            native_.compose("total", null, 0, 0, 0, 0, 0, 0, false, 0, 0) == null,
            "null labels"
        );

        System.out.println("notification smoke ok: " + checks + " checks");
    }

    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        checks++;
    }

    native String statsItems(String raw, boolean hasRaw, boolean legacySpeed);
    native String runningText(String custom, String modeDefault, String fallback);
    native String compose(
        String items,
        String labelsJson,
        long total,
        long passed,
        long filtered,
        long failed,
        long cached,
        long rewritten,
        boolean withSpeed,
        long txBps,
        long rxBps
    );
}

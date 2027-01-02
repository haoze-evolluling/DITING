package com.haoze.diting.automation;

public final class EventNative {
    private static int checks;

    public static void main(String[] args) {
        System.load(args.length > 0 ? args[0] : "diting_event_core");
        EventNative native_ = new EventNative();

        check(native_.schemaVersion().equals("diting.event/1"), "schema version");

        long before = System.currentTimeMillis();
        String envelope = native_.buildStateChanged(
            "normal", true, false, true, 1_710_000_000_000L, 0L, null
        );
        long after = System.currentTimeMillis();
        check(
            envelope.startsWith(
                "{\"data\":{\"error\":null,\"pausedUntil\":0,\"persisted\":true,"
                    + "\"reclaiming\":false,\"running\":true,"
                    + "\"startedAt\":1710000000000,\"workMode\":\"normal\"},"
                    + "\"event\":\"state_changed\",\"schema\":\"diting.event/1\","
                    + "\"source\":\"android\",\"ts\":"
            ),
            "envelope shape"
        );
        long ts = parseTs(envelope);
        check(ts >= before - 1_000 && ts <= after + 1_000, "timestamp range");

        String unknown = native_.buildStateChanged(
            "weird", false, true, false, -5L, -9L, "boom"
        );
        check(unknown.contains("\"error\":\"boom\""), "error");
        check(unknown.contains("\"workMode\":\"unknown\""), "unknown mode");
        check(unknown.contains("\"reclaiming\":true"), "reclaiming flag");
        check(unknown.contains("\"startedAt\":0"), "clamped started");
        check(unknown.contains("\"pausedUntil\":0"), "clamped paused");

        String emptyError = native_.buildStateChanged("dns", false, false, false, 0L, 0L, "");
        check(emptyError.contains("\"error\":null"), "empty error is null");
        check(emptyError.contains("\"workMode\":\"dns\""), "dns mode");

        check(
            native_.buildStateChanged(null, true, false, false, 0L, 0L, null) == null,
            "null work mode"
        );

        System.out.println("event smoke ok: " + checks + " checks");
    }

    private static long parseTs(String value) {
        String marker = "\"ts\":";
        int start = value.indexOf(marker);
        if (start < 0) throw new AssertionError("missing ts");
        int index = start + marker.length();
        int end = index;
        while (end < value.length() && Character.isDigit(value.charAt(end))) end++;
        if (end == index) throw new AssertionError("invalid ts");
        return Long.parseLong(value.substring(index, end));
    }

    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        checks++;
    }

    native String buildStateChanged(
        String workMode,
        boolean running,
        boolean reclaiming,
        boolean persisted,
        long startedAt,
        long pausedUntil,
        String error
    );
    native String schemaVersion();
}

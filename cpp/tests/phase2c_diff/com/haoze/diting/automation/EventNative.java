package com.haoze.diting.automation;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class EventNative {
    private static String enc(String value) {
        if (value == null) {
            return "<null>";
        }
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String normalizeTs(String raw) {
        if (raw == null) {
            return null;
        }
        String marker = "\"ts\":";
        int markerAt = raw.indexOf(marker);
        if (markerAt < 0) {
            throw new AssertionError("missing ts: " + raw);
        }
        int start = markerAt + marker.length();
        int end = start;
        while (end < raw.length() && Character.isDigit(raw.charAt(end))) {
            end++;
        }
        if (end == start) {
            throw new AssertionError("invalid ts: " + raw);
        }
        long ts = Long.parseLong(raw.substring(start, end));
        long now = System.currentTimeMillis();
        if (ts < now - 60_000L || ts > now + 60_000L) {
            throw new AssertionError("ts out of range: " + ts + " now=" + now);
        }
        return raw.substring(0, start) + "<ts>" + raw.substring(end);
    }

    private static void outEvent(String label, String value) {
        System.out.println(label + "=" + enc(normalizeTs(value)));
    }

    private static void outRaw(String label, String value) {
        System.out.println(label + "=" + enc(value));
    }

    public static void main(String[] args) {
        System.load(args[0]);
        EventNative n = new EventNative();

        outRaw("schemaVersion", n.schemaVersion());

        String[] modes = {
            "normal",
            "dns",
            "express",
            "unknown",
            "weird",
            "",
            " normal",
            "NORMAL",
            "模式",
            "😀",
            "normal\u0000",
        };
        String[] errors = {null, "", "boom", "错误", " ", "\u0000", "😀"};
        long[] times = {
            Long.MIN_VALUE,
            -1000L,
            -1L,
            0L,
            1L,
            42L,
            1_710_000_000_000L,
            Long.MAX_VALUE,
        };
        int index = 0;
        for (String mode : modes) {
            for (int flags = 0; flags < 8; flags++) {
                boolean running = (flags & 1) != 0;
                boolean reclaiming = (flags & 2) != 0;
                boolean persisted = (flags & 4) != 0;
                long started = times[index % times.length];
                long paused = times[(index * 3 + 1) % times.length];
                String error = errors[index % errors.length];
                outEvent(
                    "build|" + index,
                    n.buildStateChanged(
                        mode, running, reclaiming, persisted, started, paused, error
                    )
                );
                index++;
            }
        }
        for (int i = 0; i < times.length; i++) {
            outEvent(
                "time|" + i,
                n.buildStateChanged(
                    "normal", false, false, false,
                    times[i], times[times.length - 1 - i], null
                )
            );
        }
        outEvent("nullMode", n.buildStateChanged(null, true, false, false, 0, 0, null));
        outEvent("nullError", n.buildStateChanged("dns", false, false, false, 0, 0, null));
        outEvent("emptyError", n.buildStateChanged("express", false, true, true, 1, 2, ""));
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

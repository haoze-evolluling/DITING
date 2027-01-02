package com.haoze.diting.watchdog;

public final class WatchdogDiff {
    private static String step(byte[] payload) {
        if (payload == null) return "null";
        StringBuilder sb = new StringBuilder();
        for (byte b : payload) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    public static void main(String[] args) {
        System.load(args[0]);
        VpnWatchdogNative native_ = new VpnWatchdogNative();
        long h = native_.newHandle();
        System.out.println("handle " + (h != 0));
        System.out.println("start " + native_.start(h, 1000));
        long[] times = {-9223372036854775808L, -1L, 0L, 1L, 1000L, 2999L, 3000L, 3001L, 16000L, 16001L, 9223372036854775807L};
        for (long t : times) {
            System.out.println("confirm " + t + " " + step(native_.evaluate(h, t, false)));
            System.out.println("confirmOcc " + t + " " + step(native_.evaluate(h, t, true)));
        }
        native_.stop(h);
        System.out.println("stopped " + step(native_.evaluate(h, 2000, true)));
        System.out.println("start2 " + native_.start(h, 0));
        for (int i = 0; i < 12; i++) {
            long t = i * 700L;
            boolean occ = i % 3 == 1;
            System.out.println("seq " + i + " " + step(native_.evaluate(h, t, occ)));
        }
        native_.stop(h);
        native_.free(h);
        System.out.println("freedStart " + native_.start(h, 1));
        System.out.println("freedEval " + step(native_.evaluate(h, 1, false)));
        System.out.println("zeroStart " + native_.start(0, 1));
        System.out.println("negEval " + step(native_.evaluate(-1, 1, false)));
        native_.free(h);
        native_.free(0);
        native_.free(-5);
        String[] modes = {"normal", "express", "auto", "", " normal", "NORMAL", "模式", "\uD83D\uDE00"};
        for (String current : modes) {
            for (String expected : modes) {
                for (int f = 0; f < 16; f++) {
                    boolean enabled = (f & 1) != 0;
                    boolean consent = (f & 2) != 0;
                    boolean intent = (f & 4) != 0;
                    boolean extra = (f & 8) != 0;
                    System.out.println("shouldFollow " + enabled + " " + current + "|" + expected + " " + intent + " " + native_.shouldFollow(enabled, current, expected, intent));
                    System.out.println("reclaim " + enabled + " " + current + "|" + expected + " " + native_.reclaimAllowed(enabled, current, expected));
                    System.out.println("reconnect " + enabled + " " + current + "|" + expected + " " + consent + " " + intent + " " + native_.reconnectDecision(enabled, current, expected, consent, intent));
                    if (extra) {
                        System.out.println("reconnect2 " + native_.reconnectDecision(!enabled, expected, current, !consent, !intent));
                    }
                }
            }
        }
        System.out.println("nulls " + native_.shouldFollow(true, null, "normal", true) + " " + native_.reclaimAllowed(true, "normal", null) + " " + native_.reconnectDecision(true, null, "normal", false, true));
        System.out.println("nulls2 " + native_.shouldFollow(true, "normal", null, true) + " " + native_.reclaimAllowed(true, null, "normal") + " " + native_.reconnectDecision(true, "normal", null, false, true));
    }
}

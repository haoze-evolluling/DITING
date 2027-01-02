package com.haoze.diting.platform;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class NotificationNative {
    private static String enc(String value) {
        if (value == null) {
            return "<null>";
        }
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static void out(String label, String value) {
        System.out.println(label + "=" + enc(value));
    }

    public static void main(String[] args) {
        System.load(args[0]);
        NotificationNative n = new NotificationNative();

        String[] raws = {
            "",
            " ",
            "total",
            " total, ,passed,total, speed ",
            "total,,passed",
            "speed, speed",
            "a,b,a,c",
            "  ",
            "\u3000total\u00a0,\tpassed\r\n",
            "unknown",
            "total\npassed",
            "total，passed",
            "total,passed,",
            ",",
            "请求,通过,请求",
            "total,passed,filtered,failed,cached,rewritten,speed",
            "speed,total,speed",
            "total, , ,passed",
        };
        for (boolean hasRaw : new boolean[] {false, true}) {
            for (boolean legacy : new boolean[] {false, true}) {
                for (int i = 0; i < raws.length; i++) {
                    out(
                        "statsItems|" + hasRaw + "|" + legacy + "|" + i,
                        n.statsItems(raws[i], hasRaw, legacy)
                    );
                }
            }
        }
        out("statsItems|null", n.statsItems(null, true, true));

        String[] texts = {
            "",
            " ",
            "  custom  ",
            "mode",
            "\u3000",
            "\u00a0",
            "fallback",
            "中文",
            "😀",
            "a\u0000b",
            "line\nbreak",
            "  \t\r\n ",
        };
        String[] defaults = {"", " ", "mode", "  模式  ", "\u3000", "fallback"};
        for (int i = 0; i < texts.length; i++) {
            for (int j = 0; j < defaults.length; j++) {
                out(
                    "runningText|" + i + "|" + j,
                    n.runningText(texts[i], defaults[j], "fallback")
                );
            }
        }
        out("runningText|null1", n.runningText(null, "mode", "fallback"));
        out("runningText|null2", n.runningText("custom", null, "fallback"));
        out("runningText|null3", n.runningText("custom", "mode", null));

        String[] items = {
            "",
            " ",
            "\n",
            "total",
            "passed",
            "filtered",
            "failed",
            "cached",
            "rewritten",
            "speed",
            "unknown",
            " total \n passed ",
            "total\nspeed\npassed",
            "speed\ntotal",
            "total\r\npassed",
            "\u3000total\u00a0\n\u3000speed\u3000",
            "total\ntotal",
            "speed\nspeed",
            "missing\ntotal\nunknown",
            "total\n\n\npassed",
            "total\u2028passed",
            "total\tpassed",
            "total,passed",
        };
        String[] labels = {
            "",
            "not json",
            "null",
            "[]",
            "\"str\"",
            "42",
            "true",
            "{}",
            "{\"total\":\"Requests\",\"passed\":\"  \"}",
            "{\"total\":null,\"passed\":\"P\",\"filtered\":123,\"failed\":true,"
                + "\"cached\":[1,\"x\"],\"rewritten\":{\"b\":2,\"a\":1}}",
            "{\"total\":\"  Req  \",\"passed\":\"\\u3000\",\"filtered\":\"\\u00a0\"}",
            "{\"total\":\"\\ud83d\\ude00\",\"passed\":\"\\u0000\"}",
            "{\"speed\":\"Rate\"}",
            "{\"total\":1.5,\"passed\":1e30,\"filtered\":-0.0,\"failed\":1e-7,"
                + "\"cached\":18446744073709551615,\"rewritten\":1.0}",
            "{\"total\":\"Requests\"} trailing",
            "{\"total\":\"A\",\"total\":\"B\"}",
            "{\"total\":\"\\\\n\"}",
            "{\"total\":\"\\\"quoted\\\"\",\"passed\":\"\\u0001\",\"filtered\":\"\\u0000\"}",
            "{\"total\":\"请求\",\"passed\":\"通过\",\"filtered\":\"过滤\"}",
        };
        long[][] statsSets = {
            {0, 0, 0, 0, 0, 0},
            {1234, 7, 3, 1, 2, 4},
            {-1, -2, -3, -4, -5, -6},
            {Long.MIN_VALUE, Long.MAX_VALUE, 999, 1000, 999999, 1000000},
            {123, 456, 789, 1000, 1001, 999999999999L},
        };
        for (int i = 0; i < items.length; i++) {
            for (int j = 0; j < labels.length; j++) {
                long[] s = statsSets[(i + j) % statsSets.length];
                out(
                    "compose|" + i + "|" + j + "|T",
                    n.compose(
                        items[i], labels[j], s[0], s[1], s[2], s[3], s[4], s[5],
                        true, 1572864, 524288
                    )
                );
                if ((i + j) % 3 == 0) {
                    out(
                        "compose|" + i + "|" + j + "|F",
                        n.compose(
                            items[i], labels[j], s[0], s[1], s[2], s[3], s[4], s[5],
                            false, 1572864, 524288
                        )
                    );
                }
            }
        }

        long[] rates = {
            Long.MIN_VALUE,
            -1048577,
            -1,
            0,
            1,
            1023,
            1024,
            1025,
            1536,
            2047,
            2048,
            1048575,
            1048576,
            1048577,
            1101005,
            1310720,
            1572864,
            524288,
            10485760,
            1073741824,
            9223372036854775807L,
        };
        for (int i = 0; i < rates.length; i++) {
            out(
                "rates|" + i,
                n.compose(
                    "speed", "", 0, 0, 0, 0, 0, 0, true,
                    rates[i], rates[rates.length - 1 - i]
                )
            );
        }

        String allItems = "total\npassed\nfiltered\nfailed\ncached\nrewritten";
        for (int i = 0; i < statsSets.length; i++) {
            long[] s = statsSets[i];
            out(
                "stats|" + i,
                n.compose(allItems, "", s[0], s[1], s[2], s[3], s[4], s[5], true, 0, 0)
            );
        }
        out("compose|nullItems", n.compose(null, "{}", 0, 0, 0, 0, 0, 0, false, 0, 0));
        out("compose|nullLabels", n.compose("total", null, 0, 0, 0, 0, 0, 0, false, 0, 0));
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

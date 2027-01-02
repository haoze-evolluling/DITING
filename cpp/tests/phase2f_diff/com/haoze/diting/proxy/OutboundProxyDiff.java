package com.haoze.diting.proxy;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class OutboundProxyDiff {
    private static final OutboundProxyNative NATIVE = new OutboundProxyNative();

    public static void main(String[] args) throws Exception {
        System.load(args[0]);
        BufferedReader reader =
                new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            String label = parts[0];
            String method = parts[1];
            String first = parts.length > 2 ? decode(parts[2]) : null;
            String second = parts.length > 3 ? decode(parts[3]) : null;
            String result;
            try {
                result = dispatch(method, first, second);
            } catch (Throwable error) {
                result = "ERROR:" + error.getClass().getName();
            }
            System.out.println(label + "\t" + encode(result));
        }
        runHardcodedCases();
    }

    private static String dispatch(String method, String first, String second) {
        return switch (method) {
            case "normalizeProtocol" -> NATIVE.normalizeProtocol(first);
            case "normalizeScope" -> NATIVE.normalizeScope(first);
            case "normalizeTargets" -> NATIVE.normalizeTargets(first);
            case "packages" -> NATIVE.packages(first);
            case "applyUids" -> NATIVE.applyUids(first, second);
            default -> throw new IllegalArgumentException("unknown method " + method);
        };
    }

    private static void runHardcodedCases() {
        emit("java-null-protocol", NATIVE.normalizeProtocol(null));
        emit("java-null-scope", NATIVE.normalizeScope(null));
        emit("java-null-targets", NATIVE.normalizeTargets(null));
        emit("java-null-packages", NATIVE.packages(null));
        emit("java-null-apply-json", NATIVE.applyUids(null, "1"));
        emit("java-null-apply-uids", NATIVE.applyUids("{\"packages\":[]}", null));
        emit("java-null-apply-both", NATIVE.applyUids(null, null));

        emit("java-surrogate-high", NATIVE.normalizeProtocol("\uD800"));
        emit("java-surrogate-low", NATIVE.normalizeProtocol("\uDC00"));
        emit("java-surrogate-mixed", NATIVE.normalizeProtocol("HTTP\uD800"));
        emit("java-surrogate-prefix", NATIVE.normalizeScope("\uD800APPS"));
        emit("java-surrogate-pair", NATIVE.normalizeScope("\uD83D\uDE00"));
        emit("java-surrogate-reversed", NATIVE.normalizeTargets("a\uDC00\uD800b\nc"));
        emit("java-surrogate-targets", NATIVE.normalizeTargets("a\uD800b\nc"));
        emit("java-surrogate-packages", NATIVE.packages("{\"packages\":[\"a\uD800\"]}"));
        emit("java-surrogate-apply", NATIVE.applyUids("{\"packages\":[]}", "\uD800"));
        emit("java-surrogate-apply-json", NATIVE.applyUids("{\"packages\":[\"\uD800\"]}", "1"));
        emit("java-surrogate-pair-and-lone", NATIVE.normalizeTargets("\uD83D\uDE00\uD800"));
        emit("java-surrogate-nul", NATIVE.normalizeTargets("\u0000\uD800"));
        emit("java-surrogate-mixed-targets", NATIVE.normalizeTargets("a\uD800\u0000b"));
        emit("java-surrogate-packages-pair", NATIVE.packages("{\"packages\":[\"\uD83D\uDE00\uD800\"]}"));
        emit("java-nul-protocol", NATIVE.normalizeProtocol("\u0000"));
        emit("java-nul-targets", NATIVE.normalizeTargets("a\u0000b"));
        emit("java-nul-apply", NATIVE.applyUids("{\"packages\":[]}", "1\u00002"));
    }

    private static void emit(String label, String result) {
        System.out.println(label + "\t" + encode(result));
    }

    private static String decode(String token) {
        if (token.equals("null")) {
            return null;
        }
        return new String(Base64.getDecoder().decode(token), StandardCharsets.UTF_8);
    }

    private static String encode(String value) {
        if (value == null) {
            return "null";
        }
        return Base64.getEncoder()
                .encodeToString(value.getBytes(StandardCharsets.UTF_16BE));
    }
}

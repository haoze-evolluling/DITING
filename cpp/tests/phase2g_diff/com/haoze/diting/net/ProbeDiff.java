package com.haoze.diting.net;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class ProbeDiff {
    private static final ProbeNative NATIVE = new ProbeNative();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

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
            String first = parts.length > 2 ? parts[2] : "null";
            String second = parts.length > 3 ? parts[3] : "null";
            String result;
            try {
                result = dispatch(method, first, second);
            } catch (Throwable error) {
                result = "ERROR:" + error.getClass().getName();
            }
            System.out.println(label + "\t" + result);
        }
    }

    private static String dispatch(String method, String first, String second) {
        return switch (method) {
            case "sanitizeHost" -> encodeString(NATIVE.sanitizeHost(decodeString(first)));
            case "isIpLiteral" -> encodeBool(NATIVE.isIpLiteral(decodeString(first)));
            case "traceResponseLine" -> encodeBool(NATIVE.traceResponseLine(decodeString(first)));
            case "dohEndpoint" ->
                    encodeString(NATIVE.dohEndpoint(decodeString(first), decodeString(second)));
            case "buildDnsQuery" -> encodeBytes(NATIVE.buildDnsQuery(decodeBytes(first)));
            case "dnsResponseSucceeded" ->
                    encodeBool(NATIVE.dnsResponseSucceeded(decodeBytes(first)));
            case "parseDnsServerReply" ->
                    encodeBytes(NATIVE.parseDnsServerReply(decodeBytes(first)));
            case "pingSummary" -> encodeBytes(NATIVE.pingSummary(decodeBytes(first)));
            case "latencyStats" -> encodeBytes(NATIVE.latencyStats(decodeBytes(first)));
            case "traceHop" -> encodeBytes(NATIVE.traceHop(decodeBytes(first)));
            default -> throw new IllegalArgumentException("unknown method " + method);
        };
    }

    private static String decodeString(String token) {
        if (token.equals("null")) {
            return null;
        }
        if (token.length() % 4 != 0) {
            throw new IllegalArgumentException("bad utf16 hex token");
        }
        char[] chars = new char[token.length() / 4];
        for (int index = 0; index < chars.length; index++) {
            chars[index] = (char) Integer.parseInt(token.substring(index * 4, index * 4 + 4), 16);
        }
        return new String(chars);
    }

    private static byte[] decodeBytes(String token) {
        if (token.equals("null")) {
            return null;
        }
        return Base64.getDecoder().decode(token);
    }

    private static String encodeString(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder(value.length() * 4);
        for (int index = 0; index < value.length(); index++) {
            char unit = value.charAt(index);
            out.append(HEX[(unit >> 12) & 0x0F]);
            out.append(HEX[(unit >> 8) & 0x0F]);
            out.append(HEX[(unit >> 4) & 0x0F]);
            out.append(HEX[unit & 0x0F]);
        }
        return out.toString();
    }

    private static String encodeBytes(byte[] value) {
        if (value == null) {
            return "null";
        }
        return Base64.getEncoder().encodeToString(value);
    }

    private static String encodeBool(boolean value) {
        return value ? "1" : "0";
    }
}

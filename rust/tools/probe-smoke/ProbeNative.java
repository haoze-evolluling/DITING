package com.haoze.diting.net;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class ProbeNative {
    private static int checks;

    public static void main(String[] args) throws Exception {
        System.load(args.length > 0 ? args[0] : "diting_probe_core");
        ProbeNative native_ = new ProbeNative();

        check("dns.google".equals(native_.sanitizeHost(
                "  https://user:pw@dns.google:8443/dns-query?x=1#f  ")), "sanitize url");
        check("2001:db8::1".equals(native_.sanitizeHost("[2001:db8::1]:53")), "sanitize ipv6");
        check("".equals(native_.sanitizeHost(null)), "sanitize null");
        check(native_.isIpLiteral("1.2.3.4"), "literal v4");
        check(!native_.isIpLiteral("256.0.0.1"), "literal range");
        check(!native_.isIpLiteral(null), "literal null");
        check(native_.traceResponseLine(
                "From 10.0.0.1 icmp_seq=1 Time to live exceeded"), "response from");
        check(native_.traceResponseLine("time=12.3 ms"), "response time");
        check(!native_.traceResponseLine(null), "response null");
        check("https://dns.google/dns-query".equals(
                native_.dohEndpoint("https://dns.google/dns-query", "ignored")), "doh url");
        check("https://dns.quad9.net/dns-query".equals(
                native_.dohEndpoint("  ", "dns.quad9.net")), "doh host");
        check("https:///dns-query".equals(native_.dohEndpoint(null, null)), "doh null");

        byte[] query = native_.buildDnsQuery(packQuery(0xABCD, 0, "example.com"));
        check(query != null && "abcd01000001000000000000076578616d706c6503636f6d0000010001"
                .equals(toHex(query)), "build query");
        check(native_.buildDnsQuery(packQuery(0, 2, "example.com")) == null, "query bad type");
        check(native_.buildDnsQuery(packQuery(0, 0, ".")) == null, "query bad domain");
        check(native_.buildDnsQuery(null) == null, "query null");

        byte[] wire = hexToBytes(
                "8134810000010001000000000171076578616d706c6503636f6d0000010001"
                + "c00c000100010000012c000401020304");
        check(native_.dnsResponseSucceeded(wire), "response ok");
        check(!native_.dnsResponseSucceeded(null), "response null");
        wire[3] = (byte) 0x83;
        check(!native_.dnsResponseSucceeded(wire), "response rcode");

        byte[] reply = native_.parseDnsServerReply(packReply(1, hexToBytes(
                "8134810000010001000000000171076578616d706c6503636f6d0000010001"
                + "c00c000100010000012c000401020304")));
        check(reply != null && "0000000001010000012c00000007312e322e332e34".equals(toHex(reply)),
                "parse reply");
        check(native_.parseDnsServerReply(packReply(2, new byte[12])) == null, "reply bad flag");
        check(native_.parseDnsServerReply(null) == null, "reply null");

        String pingOutput =
                "64 bytes from 1.2.3.4: icmp_seq=1 ttl=57 time=12.5 ms\n"
                + "2 packets transmitted, 1 received, 50% packet loss\n"
                + "rtt min/avg/max/mdev = 12.500/12.500/12.500/0.000 ms\n";
        byte[] summary = native_.pingSummary(packText(pingOutput));
        check(summary != null, "ping payload");
        ByteBuffer ping = ByteBuffer.wrap(summary);
        check(ping.get() == 0, "ping status");
        check(ping.getInt() == 2, "ping transmitted");
        check(ping.getInt() == 1, "ping received");
        check(ping.getDouble() == 50.0, "ping loss");
        check((ping.get() & 0xFF) == 0x0F, "ping flags");
        check(ping.getDouble() == 12.5 && ping.getDouble() == 12.5
                && ping.getDouble() == 12.5 && ping.getDouble() == 0.0, "ping rtt");
        check(ping.getInt() == 2, "ping reply count");
        check(ping.getInt() == 1 && (ping.get() & 0xFF) == 3
                && ping.getDouble() == 12.5 && ping.getInt() == 57 && ping.get() == 0,
                "ping first reply");
        check(ping.getInt() == 2 && (ping.get() & 0xFF) == 0
                && ping.getDouble() == 0.0 && ping.getInt() == 0 && ping.get() == 1,
                "ping timeout reply");
        check(!ping.hasRemaining(), "ping payload length");
        byte[] noSummary = native_.pingSummary(packText("ping: unknown host\n"));
        check(noSummary != null && noSummary.length == 1 && noSummary[0] == 1, "ping status 1");
        check(native_.pingSummary(null) == null, "ping null");

        byte[] stats = native_.latencyStats(packSamples(10.0, 20.0, 30.0));
        check(stats != null, "latency payload");
        ByteBuffer latency = ByteBuffer.wrap(stats);
        check((latency.get() & 0xFF) == 0x0F, "latency flags");
        check(latency.getDouble() == 10.0 && latency.getDouble() == 20.0
                && latency.getDouble() == 30.0 && latency.getDouble() == 20.0 / 3.0
                && latency.getLong() == 20, "latency values");
        check(!latency.hasRemaining(), "latency payload length");
        byte[] emptyStats = native_.latencyStats(packSamples());
        check(emptyStats != null && emptyStats.length == 1 + 32 + 8, "latency empty length");
        ByteBuffer empty = ByteBuffer.wrap(emptyStats);
        check((empty.get() & 0xFF) == 0, "latency empty flags");
        check(empty.getDouble() == 0.0 && empty.getDouble() == 0.0
                && empty.getDouble() == 0.0 && empty.getDouble() == 0.0
                && empty.getLong() == 1, "latency empty values");
        check(native_.latencyStats(new byte[] {0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0}) == null,
                "latency malformed");
        check(native_.latencyStats(null) == null, "latency null");

        check("000300000007312e312e312e31402899999999999a".equals(toHex(
                native_.traceHop(packHop("9.9.9.9",
                        "64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=12.3 ms\n")))),
                "trace reached");
        check("01050000000b3139322e3136382e312e31".equals(toHex(
                native_.traceHop(packHop("", "From 192.168.1.1 icmp_seq=1 Destination Host Unreachable\n")))),
                "trace answered");
        check("02".equals(toHex(native_.traceHop(packHop("", "Network is unreachable\n")))),
                "trace net unreachable");
        check("03".equals(toHex(native_.traceHop(packHop("", "no output here\n")))),
                "trace no match");
        check("04".equals(toHex(native_.traceHop(packHop("", "Usage: ping\n")))),
                "trace unsupported");
        check(native_.traceHop(null) == null, "trace null");
        check(native_.traceHop(new byte[] {0, 0, 0, 1, 0}) == null, "trace malformed");

        System.out.println("probe smoke ok: " + checks + " checks");
    }

    private static byte[] packQuery(int id, int flag, String domain) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeShort(id);
        out.writeByte(flag);
        writeString(out, domain);
        return buffer.toByteArray();
    }

    private static byte[] packReply(int flag, byte[] wire) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeByte(flag);
        out.writeInt(wire.length);
        out.write(wire);
        return buffer.toByteArray();
    }

    private static byte[] packText(String text) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        writeString(new DataOutputStream(buffer), text);
        return buffer.toByteArray();
    }

    private static byte[] packHop(String resolved, String text) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        writeString(out, resolved);
        writeString(out, text);
        return buffer.toByteArray();
    }

    private static byte[] packSamples(double... samples) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeInt(samples.length);
        for (double sample : samples) {
            out.writeDouble(sample);
        }
        return buffer.toByteArray();
    }

    private static void writeString(DataOutputStream out, String value) throws Exception {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int index = 0; index < out.length; index++) {
            out[index] = (byte) Integer.parseInt(hex.substring(index * 2, index * 2 + 2), 16);
        }
        return out;
    }

    private static String toHex(byte[] bytes) {
        if (bytes == null) {
            return "null";
        }
        char[] digits = "0123456789abcdef".toCharArray();
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            int unsigned = value & 0xFF;
            out.append(digits[unsigned >> 4]);
            out.append(digits[unsigned & 0x0F]);
        }
        return out.toString();
    }

    private static void check(boolean value, String label) {
        if (!value) {
            throw new AssertionError(label);
        }
        checks++;
    }

    native String sanitizeHost(String input);
    native boolean isIpLiteral(String input);
    native boolean traceResponseLine(String line);
    native String dohEndpoint(String url, String host);
    native byte[] buildDnsQuery(byte[] packed);
    native boolean dnsResponseSucceeded(byte[] response);
    native byte[] parseDnsServerReply(byte[] packed);
    native byte[] pingSummary(byte[] packed);
    native byte[] latencyStats(byte[] packed);
    native byte[] traceHop(byte[] packed);
}

package com.haoze.diting.net;

public final class ProbeNative {
    public native String sanitizeHost(String input);

    public native boolean isIpLiteral(String input);

    public native boolean traceResponseLine(String line);

    public native String dohEndpoint(String url, String host);

    public native byte[] buildDnsQuery(byte[] packed);

    public native boolean dnsResponseSucceeded(byte[] response);

    public native byte[] parseDnsServerReply(byte[] packed);

    public native byte[] pingSummary(byte[] packed);

    public native byte[] latencyStats(byte[] packed);

    public native byte[] traceHop(byte[] packed);
}

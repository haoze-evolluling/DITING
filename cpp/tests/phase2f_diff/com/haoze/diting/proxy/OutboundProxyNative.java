package com.haoze.diting.proxy;

public final class OutboundProxyNative {
    public native String normalizeProtocol(String value);

    public native String normalizeScope(String value);

    public native String normalizeTargets(String value);

    public native String packages(String proxyJson);

    public native String applyUids(String proxyJson, String uidsCsv);
}

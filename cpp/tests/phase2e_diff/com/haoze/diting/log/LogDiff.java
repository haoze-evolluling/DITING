package com.haoze.diting.log;

public final class LogDiff {
    private LogDiff() {}

    public static void main(String[] args) {
        if (args.length != 1) {
            throw new IllegalArgumentException("usage: LogDiff <library>");
        }
        System.load(args[0]);
        LogNative nativeApi = new LogNative();
        long now = 1_700_000_000_000L;
        RowsDiff.run(nativeApi, now);
        HttpDiff.run(nativeApi, now);
        StateDiff.run(nativeApi, now);
        QueueDiff.run(nativeApi, now);
        RuntimeDiff.run(nativeApi, now);
        System.out.flush();
    }
}

package com.haoze.diting.log;

import static com.haoze.diting.log.DiffSupport.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class StateDiff {
    private StateDiff() {}

    static void run(LogNative n, long now) {
        stats(n, now);
        traffic(n, now);
        health(n, now);
        attr(n, now);
    }

    private static void stats(LogNative n, long now) {
        long stats = n.statsNew();
        outCreated("stats.new", stats);
        outBytes("stats.initial", n.statsSnapshot(stats));
        outBytes("stats.missingSnapshot", n.statsSnapshot(0));
        outBytes("stats.missingSnapshotNeg", n.statsSnapshot(-1));

        List<byte[]> dnsRows = List.of(
                dnsRow("a.test"),
                dnsRow(0, utf8("b.test"), 1, 0, utf8(""), utf8(""), 1, utf8(""), utf8(""), 0, 0,
                        utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")),
                dnsRow(0, utf8("c.test"), 1, 0, utf8(""), utf8("boom"), 0, utf8(""), utf8(""), 0,
                        0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")),
                dnsRow(0, utf8("d.test"), 1, 1, utf8("rewrite=1.2.3.4"), utf8(""), 0, utf8(""),
                        utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""),
                        utf8("")),
                dnsRow(0, utf8("e.test"), 1, 1, utf8("sub_1"), utf8(""), 0, utf8(""), utf8(""), 0,
                        0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")),
                dnsRow(0, utf8("   "), 1, 0, utf8(""), utf8(""), 0, utf8(""), utf8(""), 0, 0,
                        utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")),
                dnsRow(0, utf8("skip.qtype"), 0, 0, utf8(""), utf8(""), 0, utf8(""), utf8(""), 0,
                        0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")),
                dnsRow(0, utf8("skip.conn"), 1, 1, utf8("connection"), utf8(""), 0, utf8(""),
                        utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""),
                        utf8("")),
                dnsRow(0, utf8("skip.fw"), 1, 1, utf8("firewall:3"), utf8(""), 0, utf8(""),
                        utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""),
                        utf8("")));
        outBytes("stats.dns.rows", n.dnsBatch(stats, 0, dnsBatch(dnsRows), now));
        outBytes("stats.dns.snapshot", n.statsSnapshot(stats));

        String[] outcomes = {"allowed", "rewritten", "blocked", "invalid", "passthrough",
                "bypassed", "unsupported_protocol", "resource_bypass", "weird", ""};
        for (int index = 0; index < outcomes.length; index++) {
            byte[] payload = httpRow("p", "a.test", "https", outcomes[index], "sub_1");
            outBytes("stats.http." + index, n.httpEvent(stats, 0, payload, now));
            outBytes("stats.http." + index + ".off", n.httpEvent(stats, 2, payload, now));
        }
        outBytes("stats.http.snapshot", n.statsSnapshot(stats));
        n.statsRequestReset(stats);
        outBytes("stats.requestReset", n.statsSnapshot(stats));
        n.statsRequestReset(0);
        n.statsRequestReset(-1);
        n.statsRequestReset(stats + 999);

        outBytes("stats.rate.initial", n.rateSnapshot(stats, 1000));
        n.rateTick(stats, 1000, 2000, 1000);
        outBytes("stats.rate.first", n.rateSnapshot(stats, 1000));
        n.rateTick(stats, 1000, 2000, 2000);
        outBytes("stats.rate.after", n.rateSnapshot(stats, 2000));
        outBytes("stats.rate.edge3000", n.rateSnapshot(stats, 5000));
        outBytes("stats.rate.stale", n.rateSnapshot(stats, 5001));
        n.rateTick(stats, 5000, 7000, 2500);
        outBytes("stats.rate.slow", n.rateSnapshot(stats, 2500));
        n.rateTick(stats, 3000, 4000, 2500);
        outBytes("stats.rate.same", n.rateSnapshot(stats, 2500));
        n.rateTick(stats, 3000, 4000, 2000);
        outBytes("stats.rate.backwards", n.rateSnapshot(stats, 2000));
        n.rateTick(stats, -1000, -2000, 3000);
        outBytes("stats.rate.negative", n.rateSnapshot(stats, 3000));
        n.rateTick(stats, 100, 200, 4000);
        outBytes("stats.rate.positive", n.rateSnapshot(stats, 4000));
        n.rateTick(stats, 100, 200, 0);
        outBytes("stats.rate.zeroNow", n.rateSnapshot(stats, 4000));
        n.statsRateReset(stats);
        outBytes("stats.rate.reset", n.rateSnapshot(stats, 4000));
        outBytes("stats.rate.missing", n.rateSnapshot(0, 4000));
        n.rateTick(0, 1, 2, 3);
        n.rateTick(-1, 1, 2, 3);
        n.statsRateReset(0);
        n.statsRateReset(-1);

        n.statsFree(stats);
        outBytes("stats.freedSnapshot", n.statsSnapshot(stats));
        outBytes("stats.freedRate", n.rateSnapshot(stats, 4000));
    }

    private static byte[] trafficRequeue(
            List<String> dates, List<List<String>> packages, long tx, long rx) {
        return pack(out -> {
            out.writeInt(dates.size());
            for (int bucket = 0; bucket < dates.size(); bucket++) {
                writeString(out, dates.get(bucket));
                List<String> pkgs = packages.get(bucket);
                out.writeInt(pkgs.size());
                for (String pkg : pkgs) {
                    writeString(out, pkg);
                    out.writeLong(tx);
                    out.writeLong(rx);
                }
            }
        });
    }

    private static void traffic(LogNative n, long now) {
        long traffic = n.trafficNew();
        outCreated("traffic.new", traffic);
        outBytes("traffic.take.empty", canonicalTrafficTake(n.trafficTake(traffic)));
        outBytes("traffic.missingTake", n.trafficTake(0));
        outBytes("traffic.missingOnTick", n.trafficOnTick(0, tickPayload("2026-01-01",
                List.of(tickRow(1, 1, 1, "p")))));
        outBool("traffic.missingRequeue", n.trafficRequeue(0, trafficRequeue(
                List.of("2026-01-01"), List.of(List.of("p")), 1, 1)));
        outLong("traffic.missingBackoff", n.trafficBackoff(0, 1000));
        outBool("traffic.missingInBackoff", n.trafficInBackoff(0, 1000));
        outInt("traffic.missingClear", n.trafficClear(0));
        n.trafficResetBackoff(0);

        long[] backoffValues = new long[8];
        outLong("traffic.backoff.1", backoffValues[0] = n.trafficBackoff(traffic, 1000));
        outBool("traffic.inBackoff.1a", n.trafficInBackoff(traffic, 2999));
        outBool("traffic.inBackoff.1b", n.trafficInBackoff(traffic, 3000));
        for (int index = 1; index < backoffValues.length; index++) {
            backoffValues[index] = n.trafficBackoff(traffic, 1000 + index);
            outLong("traffic.backoff." + (index + 1), backoffValues[index]);
        }
        outBool("traffic.inBackoff.last", n.trafficInBackoff(traffic, 61000));
        outBool("traffic.inBackoff.lastEdge", n.trafficInBackoff(traffic, 62000));
        n.trafficResetBackoff(traffic);
        outBool("traffic.inBackoff.reset", n.trafficInBackoff(traffic, 0));
        outLong("traffic.backoff.reset", n.trafficBackoff(traffic, 0));
        outBool("traffic.inBackoff.zero", n.trafficInBackoff(traffic, 1999));
        outBool("traffic.inBackoff.zeroEdge", n.trafficInBackoff(traffic, 2000));
        n.trafficResetBackoff(traffic);

        List<byte[]> tickRows = List.of(
                tickRow(0, 100, 0, "skip.uid0"),
                tickRow(-1, 100, 0, "skip.neg"),
                tickRow(1, 0, 0, "skip.zero"),
                tickRow(2, -5, 10, "com.neg"),
                tickRow(3, 1000, 500, "com.b"),
                tickRow(4, 100, 0, "   "),
                tickRow(5, 100, 200, "\u00a0"),
                tickRow(6, 300, 400, "com.a"),
                tickRow(7, 50, 0, "Äpp"));
        byte[] tick = tickPayload("2026-01-01", tickRows);
        outBytes("traffic.tick.small", n.trafficOnTick(traffic, tick));
        outBytes("traffic.take.small", canonicalTrafficTake(n.trafficTake(traffic)));
        outBytes("traffic.take.emptyAgain", canonicalTrafficTake(n.trafficTake(traffic)));

        byte[] requeue = trafficRequeue(List.of("2026-01-02", "2026-01-01"),
                List.of(List.of("z.pkg", "a.pkg"), List.of("m.pkg")), 10, 20);
        outBool("traffic.requeue.valid", n.trafficRequeue(traffic, requeue));
        outBool("traffic.requeue.null", n.trafficRequeue(traffic, null));
        outBool("traffic.requeue.empty", n.trafficRequeue(traffic, new byte[0]));
        outBool("traffic.requeue.trailing",
                n.trafficRequeue(traffic, Arrays.copyOf(requeue, requeue.length + 1)));
        byte[] badUtf8 = pack(out -> {
            out.writeInt(1);
            writeRaw(out, new byte[] {(byte) 0xFF});
            out.writeInt(1);
            writeString(out, "p");
            out.writeLong(1);
            out.writeLong(2);
        });
        outBool("traffic.requeue.badUtf8", n.trafficRequeue(traffic, badUtf8));
        byte[] badPkg = pack(out -> {
            out.writeInt(1);
            writeString(out, "2026-01-01");
            out.writeInt(1);
            writeRaw(out, new byte[] {(byte) 0xFF});
            out.writeLong(1);
            out.writeLong(2);
        });
        outBool("traffic.requeue.badPkg", n.trafficRequeue(traffic, badPkg));
        byte[] truncated = Arrays.copyOf(requeue, requeue.length - 3);
        outBool("traffic.requeue.truncated", n.trafficRequeue(traffic, truncated));
        for (int length = 0; length < requeue.length; length++) {
            outBool("traffic.requeue.prefix." + length,
                    n.trafficRequeue(traffic, Arrays.copyOf(requeue, length)));
        }
        outBool("traffic.requeue.again", n.trafficRequeue(traffic, requeue));
        outBytes("traffic.take.requeued", canonicalTrafficTake(n.trafficTake(traffic)));
        outBytes("traffic.tick.merge", n.trafficOnTick(traffic, tickPayload("2026-01-01",
                List.of(tickRow(1, 7, 8, "merge.pkg")))));
        outBool("traffic.requeue.merge", n.trafficRequeue(traffic, requeue));
        outBytes("traffic.take.merged", canonicalTrafficTake(n.trafficTake(traffic)));
        outInt("traffic.clear.afterTake", n.trafficClear(traffic));
        outBool("traffic.requeue.clear", n.trafficRequeue(traffic, trafficRequeue(
                List.of("2026-01-03", "2026-01-04"),
                List.of(List.of("p1", "p2"), List.of("p3")), 1, 1)));
        outInt("traffic.clear.count", n.trafficClear(traffic));
        outBytes("traffic.take.cleared", canonicalTrafficTake(n.trafficTake(traffic)));

        outBytes("traffic.tick.null", n.trafficOnTick(traffic, null));
        outBytes("traffic.tick.empty", n.trafficOnTick(traffic, new byte[0]));
        byte[] small = tickPayload("2026-01-01", List.of(tickRow(1, 2, 3, "p")));
        outBytes("traffic.tick.trailing",
                n.trafficOnTick(traffic, Arrays.copyOf(small, small.length + 1)));
        for (int length = 0; length < small.length; length++) {
            outBytes("traffic.tick.prefix." + length,
                    n.trafficOnTick(traffic, Arrays.copyOf(small, length)));
        }
        byte[] badDate = pack(out -> {
            writeRaw(out, new byte[] {(byte) 0xFF});
            out.writeInt(0);
        });
        outBytes("traffic.tick.badDate", n.trafficOnTick(traffic, badDate));
        byte[] badTickPkg = tickPayload(utf8("2026-01-01"),
                List.of(tickRow(1, 2, 3, new byte[] {(byte) 0xFF})));
        outBytes("traffic.tick.badPkg", n.trafficOnTick(traffic, badTickPkg));
        outBytes("traffic.tick.emptyRows", n.trafficOnTick(traffic,
                tickPayload("2026-01-01", List.of())));
        outBytes("traffic.take.afterInvalid", canonicalTrafficTake(n.trafficTake(traffic)));

        long drop = n.trafficNew();
        long fourMb = 4L * 1024 * 1024;
        long fiveMb = 5L * 1024 * 1024;
        outBytes("traffic.drop.1", n.trafficOnTick(drop, tickPayload("2026-02-01",
                List.of(tickRow(1, fourMb, 0, "a"), tickRow(2, 0, fourMb, "b")))));
        outBytes("traffic.drop.2", n.trafficOnTick(drop, tickPayload("2026-02-02",
                List.of(tickRow(3, fourMb, 0, "c"), tickRow(4, 0, fourMb, "d")))));
        outBytes("traffic.drop.3", n.trafficOnTick(drop, tickPayload("2026-02-03",
                List.of(tickRow(5, fiveMb, 0, "e")))));
        outBytes("traffic.drop.take", canonicalTrafficTake(n.trafficTake(drop)));
        outBytes("traffic.drop.take2", canonicalTrafficTake(n.trafficTake(drop)));
        outBytes("traffic.drop.flushOnly", n.trafficOnTick(drop, tickPayload("2026-02-04",
                List.of(tickRow(1, 2 * 1024 * 1024, 0, "f")))));
        n.trafficFree(drop);
        outBytes("traffic.freedTake", n.trafficTake(drop));
        outBytes("traffic.freedOnTick", n.trafficOnTick(drop, tick));
        outBool("traffic.freedRequeue", n.trafficRequeue(drop, requeue));
        outLong("traffic.freedBackoff", n.trafficBackoff(drop, 1));
        outBool("traffic.freedInBackoff", n.trafficInBackoff(drop, 1));
        outInt("traffic.freedClear", n.trafficClear(drop));
        n.trafficResetBackoff(drop);

        n.trafficFree(traffic);
        outBytes("traffic.freedTake2", n.trafficTake(traffic));
    }

    private static void health(LogNative n, long now) {
        long health = n.healthNew();
        outCreated("health.new", health);
        outBytes("health.initial", n.healthSnapshot(health));
        outBytes("health.missingSnapshot", n.healthSnapshot(0));
        outBytes("health.warn.1", n.healthWarn(health, "hello", "cause1", 1_000_000));
        outBytes("health.warn.1.snapshot", n.healthSnapshot(health));
        outBytes("health.warn.2", n.healthWarn(health, "second", null, 1_001_000));
        outBytes("health.warn.2.snapshot", n.healthSnapshot(health));
        outBytes("health.warn.3", n.healthWarn(health, "third", "", 1_002_000));
        outBytes("health.warn.3.snapshot", n.healthSnapshot(health));
        outBytes("health.warn.window", n.healthWarn(health, "window", "cause2", 1_060_000));
        outBytes("health.warn.window.snapshot", n.healthSnapshot(health));
        outBytes("health.open.1",
                n.healthOpenFailure(health, "diting_normal_logs_v2",
                        "SQLiteDatabaseLockedException: locked", 1_100_000));
        outBytes("health.open.1.snapshot", n.healthSnapshot(health));
        outBytes("health.open.2",
                n.healthOpenFailure(health, "diting_express_logs_v2", null, 1_101_000));
        outBytes("health.open.2.snapshot", n.healthSnapshot(health));
        outBytes("health.open.3", n.healthOpenFailure(health, "db", "", 1_102_000));
        outBytes("health.open.3.snapshot", n.healthSnapshot(health));
        outBytes("health.open.nullDb", n.healthOpenFailure(health, null, "cause", 1_200_000));
        outBytes("health.open.nullCause", n.healthOpenFailure(health, "db", null, 1_200_000));
        outBytes("health.open.nullDbSnapshot", n.healthSnapshot(health));
        outBytes("health.warn.nullMsg", n.healthWarn(health, null, "cause", 1_200_000));
        outBytes("health.warn.nullCause", n.healthWarn(health, "msg", null, 1_200_000));
        outBytes("health.dropped.1",
                n.healthDropped(health, healthDropped(3, 0, utf8("dns_log")), 1_300_000));
        outBytes("health.dropped.1.snapshot", n.healthSnapshot(health));
        outBytes("health.dropped.2",
                n.healthDropped(health, healthDropped(2, 0, utf8("http_request_log")), 1_330_000));
        outBytes("health.dropped.2.snapshot", n.healthSnapshot(health));
        outBytes("health.dropped.zero",
                n.healthDropped(health, healthDropped(0, 0, utf8("dns_log")), 1_340_000));
        outBytes("health.dropped.neg",
                n.healthDropped(health, healthDropped(-5, 0, utf8("dns_log")), 1_350_000));
        outBytes("health.dropped.zeroSnapshot", n.healthSnapshot(health));
        outBytes("health.dropped.3",
                n.healthDropped(health, healthDropped(1, 3, utf8("x")), 1_360_000));
        outBytes("health.dropped.3.snapshot", n.healthSnapshot(health));
        for (int tag = 0; tag < 4; tag++) {
            long fresh = n.healthNew();
            outBytes("health.reason." + tag, n.healthDropped(fresh,
                    healthDropped(2 + tag, tag, utf8("tbl")), 1_000_000 + tag * 100_000));
            outBytes("health.reason." + tag + ".snapshot", n.healthSnapshot(fresh));
            n.healthFree(fresh);
        }
        outBytes("health.dropped.badTag",
                n.healthDropped(health, healthDropped(1, 4, utf8("t")), 2_000_000));
        outBytes("health.dropped.badTag255",
                n.healthDropped(health, healthDropped(1, 255, utf8("t")), 2_000_000));
        outBytes("health.dropped.badUtf8",
                n.healthDropped(health, healthDropped(1, 0, new byte[] {(byte) 0xFF}),
                        2_000_000));
        byte[] small = healthDropped(4, 1, utf8("tbl"));
        outBytes("health.dropped.null", n.healthDropped(health, null, 2_000_000));
        outBytes("health.dropped.trailing",
                n.healthDropped(health, Arrays.copyOf(small, small.length + 1), 2_000_000));
        for (int length = 0; length < small.length; length++) {
            outBytes("health.dropped.prefix." + length,
                    n.healthDropped(health, Arrays.copyOf(small, length), 2_000_000));
        }
        outBytes("health.dropped.missing", n.healthDropped(0, small, 2_000_000));
        outBytes("health.dropped.missingSnapshot", n.healthSnapshot(0));
        outBytes("health.warn.missing", n.healthWarn(0, "msg", "cause", 2_000_000));
        outBytes("health.open.missing", n.healthOpenFailure(0, "db", "cause", 2_000_000));
        outBytes("health.snapshot.final", n.healthSnapshot(health));
        n.healthFree(health);
        outBytes("health.freedSnapshot", n.healthSnapshot(health));
        outBytes("health.freedWarn", n.healthWarn(health, "msg", "cause", 3_000_000));
    }

    private static void attr(LogNative n, long now) {
        long attr = n.attrNew();
        outCreated("attr.new", attr);
        byte[] key = flowKey(1000);
        outBytes("attr.uid.missing", n.attrUidLookup(attr, key, 1000));
        outBool("attr.uid.store", n.attrUidStore(attr, key, 10001, 1000));
        outBytes("attr.uid.hit", n.attrUidLookup(attr, key, 10999));
        outBytes("attr.uid.expired", n.attrUidLookup(attr, key, 11000));
        outBytes("attr.uid.expiredEdge", n.attrUidLookup(attr, key, 10999));
        outBool("attr.uid.storeNeg", n.attrUidStore(attr, flowKey(1001), -1, 1000));
        outBytes("attr.uid.negHit", n.attrUidLookup(attr, flowKey(1001), 2999));
        outBytes("attr.uid.negExpired", n.attrUidLookup(attr, flowKey(1001), 3000));
        outBool("attr.uid.storeZero", n.attrUidStore(attr, flowKey(1002), 0, 1000));
        outBytes("attr.uid.zeroHit", n.attrUidLookup(attr, flowKey(1002), 2999));
        outBytes("attr.uid.zeroExpired", n.attrUidLookup(attr, flowKey(1002), 3000));
        outBool("attr.uid.storeFuture", n.attrUidStore(attr, flowKey(1003), 5, 1000));
        outBytes("attr.uid.futureBefore", n.attrUidLookup(attr, flowKey(1003), 999));
        outBytes("attr.uid.futureNow", n.attrUidLookup(attr, flowKey(1003), 1000));
        outBytes("attr.uid.futureEdge", n.attrUidLookup(attr, flowKey(1003), 10999));
        outBytes("attr.uid.futureExpired", n.attrUidLookup(attr, flowKey(1003), 11000));

        outBool("attr.uid.null", n.attrUidStore(attr, null, 1, 0));
        outBool("attr.uid.empty", n.attrUidStore(attr, new byte[0], 1, 0));
        outBytes("attr.uid.lookupNull", n.attrUidLookup(attr, null, 0));
        byte[] small = flowKey(2000);
        outBool("attr.uid.trailing",
                n.attrUidStore(attr, Arrays.copyOf(small, small.length + 1), 1, 0));
        outBytes("attr.uid.lookupTrailing",
                n.attrUidLookup(attr, Arrays.copyOf(small, small.length + 1), 0));
        for (int length = 0; length < small.length; length++) {
            outBool("attr.uid.prefix." + length,
                    n.attrUidStore(attr, Arrays.copyOf(small, length), 1, 0));
            outBytes("attr.uid.lookupPrefix." + length,
                    n.attrUidLookup(attr, Arrays.copyOf(small, length), 0));
        }
        byte[] badIp = flowKey(6, new byte[] {(byte) 0xFF}, 1, utf8("1.2.3.4"), 2);
        outBool("attr.uid.badIp", n.attrUidStore(attr, badIp, 1, 0));
        outBytes("attr.uid.lookupBadIp", n.attrUidLookup(attr, badIp, 0));
        outBool("attr.uid.missing", n.attrUidStore(0, key, 1, 0));
        outBytes("attr.uid.missingLookup", n.attrUidLookup(0, key, 0));

        long lru = n.attrNew();
        for (int port = 1; port <= 1024; port++) {
            n.attrUidStore(lru, flowKey(port), 10001, 0);
        }
        outBytes("attr.uid.lru.expired", n.attrUidLookup(lru, flowKey(1), 20000));
        n.attrUidStore(lru, flowKey(0), 10001, 20000);
        outBytes("attr.uid.lru.evicted", n.attrUidLookup(lru, flowKey(2), 20000));
        outBytes("attr.uid.lru.kept", n.attrUidLookup(lru, flowKey(1), 20000));
        outBytes("attr.uid.lru.promoted", n.attrUidLookup(lru, flowKey(1024), 20000));
        n.attrUidStore(lru, flowKey(5000), 10001, 20000);
        outBytes("attr.uid.lru.evicted2", n.attrUidLookup(lru, flowKey(1024), 20000));
        outBytes("attr.uid.lru.kept2", n.attrUidLookup(lru, flowKey(1), 20000));
        n.attrClear(lru);

        outBytes("attr.pkg.miss", n.attrPackageLookup(attr, 10001));
        n.attrPackageStore(attr, 10001, "com.example");
        outBytes("attr.pkg.hit", n.attrPackageLookup(attr, 10001));
        n.attrPackageStore(attr, 10002, "");
        outBytes("attr.pkg.empty", n.attrPackageLookup(attr, 10002));
        outBytes("attr.pkg.uid0", n.attrPackageLookup(attr, 0));
        outBytes("attr.pkg.uidNeg", n.attrPackageLookup(attr, -1));
        outBytes("attr.pkg.unknown", n.attrPackageLookup(attr, 20000));
        n.attrPackageStore(attr, 10001, "com.Äpp");
        outBytes("attr.pkg.unicode", n.attrPackageLookup(attr, 10001));
        n.attrPackageStore(attr, 10001, "com.overwrite");
        outBytes("attr.pkg.overwrite", n.attrPackageLookup(attr, 10001));
        n.attrPackageStore(attr, 10001, null);
        outBytes("attr.pkg.nullName", n.attrPackageLookup(attr, 10001));
        n.attrPackageStore(attr, 10003, "com.third");
        n.attrPackageStore(0, 10004, "com.nohandle");
        outBytes("attr.pkg.missingStore", n.attrPackageLookup(0, 10003));
        outBytes("attr.pkg.missingLookup", n.attrPackageLookup(0, 10001));
        n.attrClear(0);
        n.attrClear(-1);

        long pkgLru = n.attrNew();
        for (int uid = 10001; uid <= 10256; uid++) {
            n.attrPackageStore(pkgLru, uid, "com.example");
        }
        n.attrPackageStore(pkgLru, 60000, "com.last");
        outBytes("attr.pkg.lru.evicted", n.attrPackageLookup(pkgLru, 10001));
        outBytes("attr.pkg.lru.kept", n.attrPackageLookup(pkgLru, 10256));
        outBytes("attr.pkg.lru.last", n.attrPackageLookup(pkgLru, 60000));
        n.attrClear(pkgLru);
        outBytes("attr.pkg.lru.cleared", n.attrPackageLookup(pkgLru, 60000));
        outBytes("attr.pkg.cleared", n.attrPackageLookup(attr, 10001));
        outBytes("attr.uid.cleared", n.attrUidLookup(attr, key, 1000));

        n.attrFree(attr);
        outBytes("attr.freedLookup", n.attrUidLookup(attr, key, 1000));
        outBytes("attr.freedPkg", n.attrPackageLookup(attr, 10001));
        outBool("attr.freedStore", n.attrUidStore(attr, key, 1, 0));
        n.attrPackageStore(attr, 1, "x");
        n.attrClear(attr);
        n.attrFree(pkgLru);
    }
}

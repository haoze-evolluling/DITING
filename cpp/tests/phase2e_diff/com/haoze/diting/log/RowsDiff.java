package com.haoze.diting.log;

import static com.haoze.diting.log.DiffSupport.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class RowsDiff {
    private RowsDiff() {}

    static void run(LogNative n, long now) {
        dns(n, now);
        race(n, now);
        bootstrap(n, now);
        retention(n, now);
        crash(n);
    }

    private static void dns(LogNative n, long now) {
        long stats = n.statsNew();
        outCreated("dns.stats.new", stats);
        outBytes("dns.nullPacked", n.dnsBatch(stats, 0, null, now));
        outBytes("dns.badModeMinus", n.dnsBatch(stats, -1, dnsRow("a.test"), now));
        outBytes("dns.badMode3", n.dnsBatch(stats, 3, dnsRow("a.test"), now));
        outBytes("dns.badMode255", n.dnsBatch(stats, 255, dnsRow("a.test"), now));
        outBytes("dns.badMode256", n.dnsBatch(stats, 256, dnsRow("a.test"), now));
        outBytes("dns.badModeMin", n.dnsBatch(stats, Integer.MIN_VALUE, dnsRow("a.test"), now));
        outBytes("dns.badModeMax", n.dnsBatch(stats, Integer.MAX_VALUE, dnsRow("a.test"), now));
        outBytes("dns.missingStats0", n.dnsBatch(0, 0, dnsRow("a.test"), now));
        outBytes("dns.missingStatsNeg", n.dnsBatch(-1, 0, dnsRow("a.test"), now));
        outBytes("dns.missingStatsMin", n.dnsBatch(Long.MIN_VALUE, 0, dnsRow("a.test"), now));
        outBytes("dns.missingStatsMax", n.dnsBatch(Long.MAX_VALUE, 0, dnsRow("a.test"), now));
        outBytes("dns.emptyPayload", n.dnsBatch(stats, 0, new byte[0], now));
        outBytes("dns.countZero", n.dnsBatch(stats, 0, dnsBatch(List.of()), now));

        List<byte[]> rows = new ArrayList<>();
        rows.add(dnsRow("Example.com"));
        rows.add(dnsRow(1_700_000_000_123L, utf8("Ads.Example.COM"), 1, 1, utf8("sub_42,firewall:3"),
                utf8(""), 1, utf8("com.example.app"), utf8("1.2.3.4"), 12, 30, utf8("10.0.0.2"),
                utf8("phone"), utf8("udp"), utf8("cloudflare"), utf8("NOERROR"), utf8("hit")));
        rows.add(dnsRow("rewrite.test"));
        rows.add(dnsRow(0, utf8("rewrite.test"), 1, 1, utf8("rewrite=1.2.3.4"), utf8(""), 0,
                utf8(""), utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""),
                utf8("")));
        rows.add(dnsRow(0, utf8("error.test"), 1, 0, utf8(""), utf8("timeout"), 0, utf8(""), utf8(""),
                0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        rows.add(dnsRow(0, utf8("blank-error.test"), 1, 0, utf8(""), utf8("\u3000"), 0, utf8(""),
                utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        rows.add(dnsRow(0, utf8("conn.test"), 1, 1, utf8("conn:host:sub_5"), utf8(""), 0, utf8(""),
                utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        rows.add(dnsRow(0, utf8("conn2.test"), 1, 1, utf8("conn:host:ads.example.com"), utf8(""), 0,
                utf8(""), utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""),
                utf8("")));
        for (String blockedBy : List.of("sub_+12", "sub_-7", "sub_99999999999999999999",
                "firewall:1, sub_9 ", "sub_7\t, sub_8", "sub_", "sub_abc,sub_3",
                "conn:host:sub_5, sub_9")) {
            rows.add(dnsRow(0, utf8("sub.test"), 1, 1, utf8(blockedBy), utf8(""), 0, utf8(""),
                    utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        }
        rows.add(dnsRow(0, utf8("   "), 1, 0, utf8(""), utf8(""), 0, utf8(""), utf8(""), 0, 0,
                utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        rows.add(dnsRow(0, utf8("\u3000"), 1, 0, utf8(""), utf8(""), 0, utf8(""), utf8(""), 0, 0,
                utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        rows.add(dnsRow(0, utf8("ÄÖÜΣ Example.COM"), 28, 0, utf8(""), utf8(""), 0, utf8(""),
                utf8(""), -5, -1, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        rows.add(dnsRow(0, utf8("İSTANBUL"), 1, 0, utf8(""), utf8(""), 0, utf8("\u00a0"), utf8(""),
                5, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        rows.add(dnsRow(-5, utf8("timestamp.test"), 0, 0, utf8(""), utf8(""), 2, utf8(""),
                utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8("")));
        for (int index = 0; index < rows.size(); index++) {
            byte[] payload = dnsBatch(List.of(rows.get(index)));
            outBytes("dns.row." + index + ".all", n.dnsBatch(stats, 0, payload, now));
            outBytes("dns.row." + index + ".blocked", n.dnsBatch(stats, 1, payload, now));
            outBytes("dns.row." + index + ".off", n.dnsBatch(stats, 2, payload, now));
        }
        outBytes("dns.statsSnapshot", n.statsSnapshot(stats));

        byte[] twoRows = dnsBatch(List.of(dnsRow("first.test"), dnsRow("second.test")));
        outBytes("dns.batch.two.all", n.dnsBatch(stats, 0, twoRows, now));
        outBytes("dns.batch.two.blocked", n.dnsBatch(stats, 1, twoRows, now));
        outBytes("dns.batch.two.off", n.dnsBatch(stats, 2, twoRows, now));
        byte[] blankSecond = dnsBatch(List.of(dnsRow("first.test"), dnsRow("   ")));
        outBytes("dns.batch.blank", n.dnsBatch(stats, 0, blankSecond, now));
        byte[] invalidSecond = dnsBatch(List.of(dnsRow("first.test"),
                dnsRow(0, new byte[] {(byte) 0xFF}, 1, 0, utf8(""), utf8(""), 0, utf8(""),
                        utf8(""), 0, 0, utf8(""), utf8(""), utf8(""), utf8(""), utf8(""),
                        utf8(""))));
        outBytes("dns.batch.invalidSecond", n.dnsBatch(stats, 0, invalidSecond, now));
        outBytes("dns.batch.offInvalid",
                n.dnsBatch(stats, 2, invalidSecond, now));
        byte[] trailing = Arrays.copyOf(twoRows, twoRows.length + 1);
        outBytes("dns.batch.trailing", n.dnsBatch(stats, 0, trailing, now));
        outBytes("dns.statsSnapshot2", n.statsSnapshot(stats));

        List<byte[]> invalidRows = new ArrayList<>();
        for (int field = 0; field < 11; field++) {
            byte[] bad = new byte[] {(byte) 0xFF};
            byte[] empty = utf8("");
            byte[] domain = field == 0 ? bad : utf8("bad.test");
            byte[] blockedBy = field == 1 ? bad : empty;
            byte[] error = field == 2 ? bad : empty;
            byte[] app = field == 3 ? bad : empty;
            byte[] resolved = field == 4 ? bad : empty;
            byte[] clientIp = field == 5 ? bad : empty;
            byte[] clientName = field == 6 ? bad : empty;
            byte[] protocol = field == 7 ? bad : empty;
            byte[] upstream = field == 8 ? bad : empty;
            byte[] rcode = field == 9 ? bad : empty;
            byte[] cacheHit = field == 10 ? bad : empty;
            invalidRows.add(dnsRow(0, domain, 1, 0, blockedBy, error, 0, app, resolved, 0, 0,
                    clientIp, clientName, protocol, upstream, rcode, cacheHit));
        }
        for (int index = 0; index < invalidRows.size(); index++) {
            outBytes("dns.badUtf8." + index,
                    n.dnsBatch(stats, 0, dnsBatch(List.of(invalidRows.get(index))), now));
        }
        outBytes("dns.statsSnapshot3", n.statsSnapshot(stats));

        byte[] small = dnsRow("prefix.test");
        for (int length = 0; length < small.length; length++) {
            outBytes("dns.prefix." + length,
                    n.dnsBatch(stats, 0, Arrays.copyOf(small, length), now));
        }
        outBytes("dns.statsSnapshot4", n.statsSnapshot(stats));

        long queue = n.queueNew(0);
        outCreated("dns.queue", queue);
        outBytes("dns.submit.all",
                n.dnsBatchSubmit(stats, queue, 0, twoRows, now));
        outInt("dns.submit.pending1", n.queuePendingLen(queue));
        outBytes("dns.submit.blocked",
                n.dnsBatchSubmit(stats, queue, 1, twoRows, now));
        outInt("dns.submit.pending2", n.queuePendingLen(queue));
        outBytes("dns.submit.off", n.dnsBatchSubmit(stats, queue, 2, twoRows, now));
        outInt("dns.submit.pending3", n.queuePendingLen(queue));
        outBytes("dns.submit.emptyBlocked",
                n.dnsBatchSubmit(stats, queue, 1, dnsBatch(List.of(dnsRow("   "))), now));
        outInt("dns.submit.pending4", n.queuePendingLen(queue));
        outBytes("dns.submit.missingQueue", n.dnsBatchSubmit(stats, 0, 0, twoRows, now));
        outBytes("dns.submit.missingStats", n.dnsBatchSubmit(0, queue, 0, twoRows, now));
        outBytes("dns.submit.nullPacked", n.dnsBatchSubmit(stats, queue, 0, null, now));
        outBytes("dns.submit.badMode", n.dnsBatchSubmit(stats, queue, 9, twoRows, now));
        n.queueFree(queue);
        outBytes("dns.submit.freedQueue", n.dnsBatchSubmit(stats, queue, 0, twoRows, now));

        long bigQueue = n.queueNew(0);
        List<byte[]> many = new ArrayList<>();
        for (int index = 0; index < 200; index++) {
            many.add(dnsRow("bulk" + index + ".test"));
        }
        outBytes("dns.submit.full",
                n.dnsBatchSubmit(stats, bigQueue, 0, dnsBatch(many), now));
        outInt("dns.submit.fullPending", n.queuePendingLen(bigQueue));
        n.queueMarkClosed(bigQueue);
        outBytes("dns.submit.closed", n.dnsBatchSubmit(stats, bigQueue, 0, twoRows, now));
        outBytes("dns.submit.closedEmpty", n.dnsBatchSubmit(stats, bigQueue, 2, twoRows, now));
        n.queueFree(bigQueue);
        outBytes("dns.statsSnapshot5", n.statsSnapshot(stats));

        n.statsFree(stats);
        outBytes("dns.freedStatsSnapshot", n.statsSnapshot(stats));
        outBytes("dns.freedStatsBatch", n.dnsBatch(stats, 0, dnsRow("a.test"), now));
    }

    private static void race(LogNative n, long now) {
        outBytes("race.null", n.raceRow(null, now));
        outBytes("race.empty", n.raceRow(new byte[0], now));
        outBytes("race.valid", n.raceRow(raceRow(" Example.COM "), now));
        outBytes("race.blank", n.raceRow(raceRow("  "), now));
        outBytes("race.unicodeBlank", n.raceRow(raceRow("\u3000"), now));
        outBytes("race.unicode", n.raceRow(raceRow("ÄÖÜΣ Example.COM"), now));
        outBytes("race.whitespace",
                n.raceRow(raceRow(utf8("  p1  "), 28, utf8("  race  "), 3, 1, 40,
                        utf8("  p1  "), 5, utf8("\u00a0"), 0, 1, 2, utf8("  err  ")), now));
        outBytes("race.negativeElapsed",
                n.raceRow(raceRow(utf8("neg.test"), 1, utf8(""), -1, 2, -9, utf8(""),
                        -5, utf8("w"), 0, 0, 1, utf8("\u3000")), now));
        outBytes("race.badUtf8Query",
                n.raceRow(raceRow(new byte[] {(byte) 0xFF}, 1, utf8(""), 0, 0, 0, utf8(""), 0,
                        utf8(""), 0, 0, 0, utf8("")), now));
        outBytes("race.badUtf8Error",
                n.raceRow(raceRow(utf8("a.test"), 1, utf8("s"), 1, 0, 0, utf8(""), 0, utf8(""), 0,
                        0, 0, new byte[] {(byte) 0xFF}), now));
        byte[] trailing = raceRow("a.test");
        outBytes("race.trailing", n.raceRow(Arrays.copyOf(trailing, trailing.length + 1), now));
        for (int length = 0; length < trailing.length; length++) {
            outBytes("race.prefix." + length, n.raceRow(Arrays.copyOf(trailing, length), now));
        }

        outBytes("race.batch.empty", n.raceRows(raceBatch(List.of()), now));
        outBytes("race.batch.mixed",
                n.raceRows(raceBatch(List.of(raceRow(" Example.COM "), raceRow("  "),
                        raceRow("Second.test"))), now));
        outBytes("race.batch.invalid",
                n.raceRows(raceBatch(List.of(raceRow("a.test"),
                        raceRow(utf8(""), 1, new byte[] {(byte) 0xFF}, 0, 0, 0, utf8(""), 0,
                                utf8(""), 0, 0, 0, utf8("")))), now));
        outBytes("race.batch.trailing",
                n.raceRows(Arrays.copyOf(raceBatch(List.of(raceRow("a.test"))),
                        raceBatch(List.of(raceRow("a.test"))).length + 1), now));
        outBytes("race.batch.null", n.raceRows(null, now));

        long queue = n.queueNew(0);
        byte[] batch = raceBatch(List.of(raceRow("a.test"), raceRow("  "), raceRow("b.test")));
        outBytes("race.submit.valid", n.raceRowsSubmit(queue, batch, now));
        outInt("race.submit.pending", n.queuePendingLen(queue));
        outBytes("race.submit.empty", n.raceRowsSubmit(queue, raceBatch(List.of()), now));
        outBytes("race.submit.missingQueue", n.raceRowsSubmit(0, batch, now));
        outBytes("race.submit.null", n.raceRowsSubmit(queue, null, now));
        outBytes("race.submit.invalid",
                n.raceRowsSubmit(queue, new byte[0], now));
        n.queueMarkClosed(queue);
        outBytes("race.submit.closed", n.raceRowsSubmit(queue, batch, now));
        outBytes("race.submit.closedEmpty",
                n.raceRowsSubmit(queue, raceBatch(List.of(raceRow(" "))), now));
        n.queueFree(queue);
        outBytes("race.submit.freed", n.raceRowsSubmit(queue, batch, now));
    }

    private static void bootstrap(LogNative n, long now) {
        outBytes("boot.null", n.bootstrapRow(null, now));
        outBytes("boot.valid", n.bootstrapRow(bootstrapRow("DNS.Google"), now));
        outBytes("boot.blankHost", n.bootstrapRow(bootstrapRow("   "), now));
        outBytes("boot.unicodeBlankHost", n.bootstrapRow(bootstrapRow("\u3000"), now));
        outBytes("boot.blankIdName",
                n.bootstrapRow(bootstrapRow(utf8(""), utf8(""), utf8("1.1.1.1"), utf8("a.test"), 1,
                        7, 0, utf8("")), now));
        outBytes("boot.blankIdName2",
                n.bootstrapRow(bootstrapRow(utf8(""), utf8("Cloudflare"), utf8("1.1.1.1"),
                        utf8("a.test"), 0, 0, 1, utf8("  err  ")), now));
        outBytes("boot.unicodeHost",
                n.bootstrapRow(bootstrapRow("DNS.Google"), now - 1));
        outBytes("boot.badUtf8Host",
                n.bootstrapRow(bootstrapRow(utf8(""), utf8(""), utf8(""), new byte[] {(byte) 0xFF},
                        0, 0, 0, utf8("")), now));
        byte[] valid = bootstrapRow("a.test");
        byte[] trailing = Arrays.copyOf(valid, valid.length + 1);
        outBytes("boot.trailing", n.bootstrapRow(trailing, now));
        for (int length = 0; length < valid.length; length++) {
            outBytes("boot.prefix." + length, n.bootstrapRow(Arrays.copyOf(valid, length), now));
        }

        outBytes("boot.batch.empty", n.bootstrapRows(bootstrapBatch(List.of()), now));
        outBytes("boot.batch.mixed",
                n.bootstrapRows(bootstrapBatch(List.of(bootstrapRow("DNS.Google"),
                        bootstrapRow(""), bootstrapRow("b.test"))), now));
        outBytes("boot.batch.invalid",
                n.bootstrapRows(bootstrapBatch(List.of(bootstrapRow("a.test"),
                        bootstrapRow(utf8(""), utf8(""), utf8(""), new byte[] {(byte) 0xFF}, 0, 0,
                                0, utf8("")))), now));
        outBytes("boot.batch.trailing",
                n.bootstrapRows(Arrays.copyOf(bootstrapBatch(List.of(bootstrapRow("a.test"))),
                        bootstrapBatch(List.of(bootstrapRow("a.test"))).length + 1), now));
        outBytes("boot.batch.null", n.bootstrapRows(null, now));

        long queue = n.queueNew(0);
        byte[] batch = bootstrapBatch(List.of(bootstrapRow("DNS.Google"), bootstrapRow("")));
        outBytes("boot.submit.valid", n.bootstrapRowsSubmit(queue, batch, now));
        outInt("boot.submit.pending", n.queuePendingLen(queue));
        outBytes("boot.submit.empty", n.bootstrapRowsSubmit(queue, bootstrapBatch(List.of()), now));
        outBytes("boot.submit.missingQueue", n.bootstrapRowsSubmit(0, batch, now));
        outBytes("boot.submit.null", n.bootstrapRowsSubmit(queue, null, now));
        outBytes("boot.submit.invalid", n.bootstrapRowsSubmit(queue, new byte[0], now));
        n.queueMarkClosed(queue);
        outBytes("boot.submit.closed", n.bootstrapRowsSubmit(queue, batch, now));
        outBytes("boot.submit.closedEmpty",
                n.bootstrapRowsSubmit(queue, bootstrapBatch(List.of(bootstrapRow(""))), now));
        n.queueFree(queue);
    }

    private static void retention(LogNative n, long now) {
        outBytes("ret.null", n.retentionPlan(null));
        outBytes("ret.defaults", n.retentionPlan(retentionPayload(0, 0, 0, 0, now)));
        outBytes("ret.values", n.retentionPlan(retentionPayload(1, 14, 1, 60, now)));
        outBytes("ret.clampLow", n.retentionPlan(retentionPayload(1, -3, 1, 0, now)));
        outBytes("ret.clampHigh", n.retentionPlan(retentionPayload(1, 90, 1, 1000, now)));
        outBytes("ret.extremeValues",
                n.retentionPlan(retentionPayload(1, Integer.MIN_VALUE, 1, Integer.MAX_VALUE, now)));
        outBytes("ret.now0", n.retentionPlan(retentionPayload(0, 0, 0, 0, 0)));
        outBytes("ret.nowNeg", n.retentionPlan(retentionPayload(0, 0, 0, 0, -1)));
        outBytes("ret.nowMax",
                n.retentionPlan(retentionPayload(0, 0, 0, 0, Long.MAX_VALUE)));
        for (int tag : new int[] {2, 3, 255}) {
            outBytes("ret.badTag." + tag, n.retentionPlan(retentionPayload(tag, 0, 0, 0, now)));
            outBytes("ret.badTag2." + tag, n.retentionPlan(retentionPayload(0, 0, tag, 0, now)));
        }
        byte[] valid = retentionPayload(1, 7, 1, 30, now);
        byte[] trailing = Arrays.copyOf(valid, valid.length + 1);
        outBytes("ret.trailing", n.retentionPlan(trailing));
        for (int length = 0; length < valid.length; length++) {
            outBytes("ret.prefix." + length, n.retentionPlan(Arrays.copyOf(valid, length)));
        }
    }

    private static void crash(LogNative n) {
        List<byte[]> lines = List.of(utf8("--------- beginning of crash"),
                utf8("FATAL EXCEPTION: main"), utf8("Process: com.haoze.diting, PID: 1"),
                utf8("java.lang.IllegalStateException"), utf8("--------- beginning of crash"),
                utf8("FATAL EXCEPTION: main"), utf8("Process: com.other.app, PID: 2"),
                utf8("--------- beginning of system"),
                utf8("*** *** *** *** *** *** *** *** *** *** *** *** *** *** *** ***"),
                utf8("pid: 3, tid: 3, name: x  >>> com.haoze.diting <<<"));
        outBytes("crash.basic", n.crashSelect(crashPayload(utf8("com.haoze.diting"), lines)));
        outBytes("crash.other", n.crashSelect(crashPayload(utf8("com.other.app"), lines)));
        outBytes("crash.blankPackage", n.crashSelect(crashPayload(utf8(""), lines)));
        outBytes("crash.noLines", n.crashSelect(crashPayload(utf8("x"), List.of())));
        outBytes("crash.noHeader",
                n.crashSelect(crashPayload(utf8("second"), List.of(utf8("first"), utf8("second")))));
        outBytes("crash.null", n.crashSelect(null));
        outBytes("crash.empty", n.crashSelect(new byte[0]));
        outBytes("crash.badUtf8Package",
                n.crashSelect(crashPayload(new byte[] {(byte) 0xFF}, List.of(utf8("a")))));
        outBytes("crash.badUtf8Line",
                n.crashSelect(crashPayload(utf8("x"), List.of(utf8("a"),
                        new byte[] {(byte) 0xFF}))));
        byte[] valid = crashPayload(utf8("com.haoze.diting"),
                List.of(utf8("--------- beginning of crash"), utf8("keep com.haoze.diting")));
        byte[] trailing = Arrays.copyOf(valid, valid.length + 1);
        outBytes("crash.trailing", n.crashSelect(trailing));
        for (int length = 0; length < valid.length; length++) {
            outBytes("crash.prefix." + length, n.crashSelect(Arrays.copyOf(valid, length)));
        }
    }
}

package com.haoze.diting.log;

import static com.haoze.diting.log.DiffSupport.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class HttpDiff {
    private HttpDiff() {}

    static void run(LogNative n, long now) {
        long stats = n.statsNew();
        outCreated("http.stats.new", stats);
        outBytes("http.nullPacked", n.httpEvent(stats, 0, null, now));
        outBytes("http.empty", n.httpEvent(stats, 0, new byte[0], now));
        outBytes("http.badModeMinus", n.httpEvent(stats, -1, httpRow("p", "a.test", "https",
                "blocked", "sub_1"), now));
        outBytes("http.badMode3", n.httpEvent(stats, 3, httpRow("p", "a.test", "https",
                "blocked", "sub_1"), now));
        outBytes("http.missingStats", n.httpEvent(0, 0, httpRow("p", "a.test", "https",
                "blocked", "sub_1"), now));

        List<byte[]> rows = new ArrayList<>();
        rows.add(httpRow("com.example.app", "Example.COM", "https", "blocked",
                "sub_42,firewall:3"));
        rows.add(httpRow("com.example.app", "a.test", "http", "allowed", ""));
        rows.add(httpRow("com.example.app", "b.test", "https", "passthrough", ""));
        rows.add(httpRow("com.example.app", "c.test", "https", "Allowed", ""));
        rows.add(httpRow("com.example.app", "d.test", "https", "rewritten", "rewrite=1.2.3.4"));
        rows.add(httpRow("com.example.app", "e.test", "https", "invalid", ""));
        rows.add(httpRow("com.example.app", "f.test", "https", "", ""));
        rows.add(httpRow("com.example.app", "g.test", "https", "  ", "  "));
        rows.add(httpRow("com.example.app", "h.test", "https", "blocked", "\u3000"));
        rows.add(httpRow("", "  ", "", "blocked", "sub_+12"));
        rows.add(httpRow("  ", "\u00a0", "  ", "blocked", "sub_-7"));
        rows.add(httpRow("com.ÄÖÜ", "İSTANBUL.test", "QUIC", "blocked",
                "conn:host:ads.example.com, sub_9 "));
        rows.add(httpRow("com.example.app", "i.test", "https", "blocked", "sub_99999999999999999999"));
        for (int index = 0; index < rows.size(); index++) {
            byte[] payload = httpBatch(List.of(rows.get(index)));
            outBytes("http.row." + index + ".all", n.httpEvent(stats, 0, payload, now));
            outBytes("http.row." + index + ".blocked", n.httpEvent(stats, 1, payload, now));
            outBytes("http.row." + index + ".off", n.httpEvent(stats, 2, payload, now));
        }
        outBytes("http.statsSnapshot", n.statsSnapshot(stats));

        for (int field = 0; field < 5; field++) {
            byte[] bad = new byte[] {(byte) 0xFF};
            byte[] empty = utf8("");
            byte[] packageName = field == 0 ? bad : utf8("p");
            byte[] authority = field == 1 ? bad : empty;
            byte[] protocol = field == 2 ? bad : empty;
            byte[] outcome = field == 3 ? bad : empty;
            byte[] rule = field == 4 ? bad : empty;
            byte[] payload = httpRow(packageName, authority, protocol, outcome, rule);
            outBytes("http.badUtf8." + field, n.httpEvent(stats, 0, payload, now));
        }
        byte[] small = httpRow("p", "a.test", "https", "blocked", "sub_1");
        outBytes("http.trailing", n.httpEvent(stats, 0,
                Arrays.copyOf(small, small.length + 1), now));
        for (int length = 0; length < small.length; length++) {
            outBytes("http.prefix." + length,
                    n.httpEvent(stats, 0, Arrays.copyOf(small, length), now));
        }
        outBytes("http.statsSnapshot2", n.statsSnapshot(stats));

        long queue = n.queueNew(1);
        outCreated("http.queue", queue);
        List<byte[]> mixed = List.of(
                httpRow("p", "a.test", "https", "blocked", "sub_1"),
                httpRow("p", "b.test", "https", "allowed", ""),
                httpRow("p", "c.test", "https", "rewritten", "rewrite=1.2.3.4"));
        byte[] batch = httpBatch(mixed);
        outBytes("http.events.all", n.httpEvents(stats, queue, 0, batch, now));
        outInt("http.events.pending1", n.queuePendingLen(queue));
        outBytes("http.events.blocked", n.httpEvents(stats, queue, 1, batch, now));
        outInt("http.events.pending2", n.queuePendingLen(queue));
        outBytes("http.events.off", n.httpEvents(stats, queue, 2, batch, now));
        outInt("http.events.pending3", n.queuePendingLen(queue));
        outBytes("http.events.empty", n.httpEvents(stats, queue, 0, httpBatch(List.of()), now));
        outBytes("http.events.null", n.httpEvents(stats, queue, 0, null, now));
        outBytes("http.events.badMode", n.httpEvents(stats, queue, 4, batch, now));
        outBytes("http.events.missingQueue", n.httpEvents(stats, 0, 0, batch, now));
        outBytes("http.events.missingStats", n.httpEvents(0, queue, 0, batch, now));
        outBytes("http.events.trailing", n.httpEvents(stats, queue, 0,
                Arrays.copyOf(batch, batch.length + 1), now));
        byte[] badSecond = httpBatch(List.of(
                httpRow("p", "a.test", "https", "blocked", "sub_1"),
                httpRow(new byte[] {(byte) 0xFF}, utf8(""), utf8(""), utf8(""), utf8(""))));
        outBytes("http.events.badSecond", n.httpEvents(stats, queue, 0, badSecond, now));
        outInt("http.events.pending4", n.queuePendingLen(queue));
        outBytes("http.statsSnapshot3", n.statsSnapshot(stats));

        List<byte[]> many = new ArrayList<>();
        for (int index = 0; index < 200; index++) {
            many.add(httpRow("p", "bulk" + index + ".test", "https", "blocked", "sub_1"));
        }
        outBytes("http.events.full", n.httpEvents(stats, queue, 0, httpBatch(many), now));
        outInt("http.events.fullPending", n.queuePendingLen(queue));
        n.queueMarkClosed(queue);
        outBytes("http.events.closed", n.httpEvents(stats, queue, 0, batch, now));
        outBytes("http.events.closedEmpty", n.httpEvents(stats, queue, 2, batch, now));
        outBytes("http.statsSnapshot4", n.statsSnapshot(stats));
        n.queueFree(queue);

        long smallQueue = n.queueNew(1);
        List<byte[]> filler = new ArrayList<>();
        for (int index = 0; index < 4998; index++) {
            filler.add(queueRow(utf8("filler")));
        }
        outBytes("http.events.fill", n.queueSubmitMany(smallQueue, queueRows(filler), now));
        outBytes("http.events.overflow", n.httpEvents(stats, smallQueue, 0, batch, now));
        outInt("http.events.overflowPending", n.queuePendingLen(smallQueue));
        n.queueFree(smallQueue);

        n.statsFree(stats);
        outBytes("http.freedStats", n.statsSnapshot(stats));
        outBytes("http.freedStatsEvent", n.httpEvent(stats, 0, batch, now));
    }
}

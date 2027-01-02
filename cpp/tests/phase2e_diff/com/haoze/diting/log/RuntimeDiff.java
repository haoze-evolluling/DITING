package com.haoze.diting.log;

import static com.haoze.diting.log.DiffSupport.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class RuntimeDiff {
    private RuntimeDiff() {}

    static void run(LogNative n, long now) {
        events(n, now);
        capture(n);
        store(n);
        mirror(n);
    }

    private static List<byte[][]> fields(String... pairs) {
        List<byte[][]> out = new ArrayList<>();
        for (int index = 0; index + 1 < pairs.length; index += 2) {
            out.add(new byte[][] {utf8(pairs[index]), utf8(pairs[index + 1])});
        }
        return out;
    }

    private static byte[] event(String time, int level, String module, String code,
            String... pairs) {
        return eventRow(utf8(time), level, utf8(module), utf8(code), fields(pairs));
    }

    private static byte[] eventRaw(byte[] time, int level, byte[] module, byte[] code,
            List<byte[][]> fields) {
        return eventRow(time, level, module, code, fields);
    }

    private static void events(LogNative n, long now) {
        long gate = n.runtimeEventNew(1, 5000);
        outCreated("event.gate.new", gate);
        outBytes("event.line.null", n.runtimeEventLine(gate, null, now));
        outBytes("event.line.empty", n.runtimeEventLine(gate, new byte[0], now));
        long invalidLevel = n.runtimeEventNew(-1, 1000);
        outCreated("event.invalidLevel.new", invalidLevel);
        outBytes("event.invalidLevel.info", n.runtimeEventLine(invalidLevel,
                event("t", 1, "m", "c"), now));
        outBytes("event.invalidLevel.debug", n.runtimeEventLine(invalidLevel,
                event("t", 0, "m", "c"), now));
        n.runtimeEventFree(invalidLevel);
        outBytes("event.missing.line", n.runtimeEventLine(0, event("t", 1, "m", "c"), now));
        n.runtimeEventSetLevel(0, 0);
        n.runtimeEventFree(0);

        byte[] basic = event("2026-01-02 03:04:05.123", 2, "service", "engine.start",
                "mode", "normal", "error", "connect timeout");
        outBytes("event.basic", n.runtimeEventLine(gate, basic, now));
        outBytes("event.debug.filtered",
                n.runtimeEventLine(gate, event("t", 0, "m", "c"), now));
        outBytes("event.warn", n.runtimeEventLine(gate,
                event("t", 2, "m", "c"), now));
        outBytes("event.fatal", n.runtimeEventLine(gate,
                event("t", 4, "m", "c"), now));
        outBytes("event.badLevel5", n.runtimeEventLine(gate,
                event("t", 5, "m", "c"), now));
        outBytes("event.badLevel255", n.runtimeEventLine(gate,
                event("t", 255, "m", "c"), now));

        outBytes("event.fields.none", n.runtimeEventLine(gate,
                event("t", 1, "mod", "code"), now));
        List<byte[][]> manyFields = new ArrayList<>();
        for (int index = 0; index < 26; index++) {
            manyFields.add(new byte[][] {utf8("k" + index), utf8("v" + index)});
        }
        outBytes("event.fields.many", n.runtimeEventLine(gate,
                eventRaw(utf8("t"), 1, utf8("m"), utf8("c"), manyFields), now));
        outBytes("event.fields.quotes", n.runtimeEventLine(gate,
                event("t", 3, "db", "open.fail", "cause", "bad \"x\"=1\\2\nnext line\tend\r"),
                now));
        outBytes("event.fields.emptyValue", n.runtimeEventLine(gate,
                event("t", 1, "m", "c", "empty", "", "space", "  a  "), now));
        outBytes("event.fields.long", n.runtimeEventLine(gate,
                event("t", 1, "m", "c", "big", "z".repeat(250)), now));
        outBytes("event.fields.exact240", n.runtimeEventLine(gate,
                event("t", 1, "m", "c", "big", "z".repeat(240)), now));
        outBytes("event.fields.241", n.runtimeEventLine(gate,
                event("t", 1, "m", "c", "big", "z".repeat(241)), now));
        outBytes("event.tokens.weird", n.runtimeEventLine(gate,
                event("t", 1, "mod name", "code=name", "key name", "value"), now));
        outBytes("event.tokens.emptyModule", n.runtimeEventLine(gate,
                event("t", 1, "", "", "k", "v"), now));
        outBytes("event.tokens.long", n.runtimeEventLine(gate,
                event("t", 1, "m".repeat(60), "c".repeat(60), "k", "v"), now));
        outBytes("event.tokens.unicode", n.runtimeEventLine(gate,
                event("t", 1, "ÄÖÜΣ Module", "Код", "ключ", "value"), now));
        outBytes("event.time.empty", n.runtimeEventLine(gate,
                event("", 1, "m", "c"), now));
        outBytes("event.time.trim", n.runtimeEventLine(gate,
                event("  \t2026-01-02\u3000 ", 1, "m", "c"), now));
        outBytes("event.time.control", n.runtimeEventLine(gate,
                event(" a\u0001b\u007fc\u0085d ", 1, "m", "c"), now));
        outBytes("event.time.unicodeTrim", n.runtimeEventLine(gate,
                event("\u3000\u00a0t\u00a0\u3000", 1, "m", "c"), now));

        String[] sensitive = {"token", "access_token", "refresh_token", "password", "passwd",
                "pwd", "secret", "api_key", "apikey", "auth", "authorization", "subscribe",
                "subscription", "session", "cookie", "sig", "signature"};
        for (int index = 0; index < sensitive.length; index++) {
            String key = sensitive[index];
            outBytes("event.redact.key." + index, n.runtimeEventLine(gate,
                    event("t", 1, "m", "c", "v", "pre " + key + "=secret&x=1"), now));
        }
        String[] redactions = {
                "https://user:p@ssw0rd!@example.com/path?token=s3cr3t-abc&x=1",
                "http://a@b@c/",
                "ftp://host/path",
                "not a url://x@y",
                "Bearer abc123",
                "bearer\t\txyz",
                "XBearer abc",
                "Bearer",
                "Bearer ",
                "Authorization: Bearer tok en",
                "TOKEN=abc&next=1",
                "mytoken=abc",
                "token = abc",
                "token=abc def",
                "token=a;b,c'd)e]f}g#h",
                "password=\"quoted\"",
                "a=1&access_token=2&b=3",
                "sig=abc&signature=def&session=ghi",
                "cookie=xyz; other=1",
                "secret=val",
        };
        for (int index = 0; index < redactions.length; index++) {
            outBytes("event.redact.case." + index, n.runtimeEventLine(gate,
                    event("t", 1, "m", "c", "v", redactions[index]), now));
        }

        for (int field = 0; field < 5; field++) {
            byte[] bad = new byte[] {(byte) 0xFF};
            byte[] time = field == 0 ? bad : utf8("t");
            byte[] module = field == 1 ? bad : utf8("m");
            byte[] code = field == 2 ? bad : utf8("c");
            List<byte[][]> list = new ArrayList<>();
            if (field == 3) {
                list.add(new byte[][] {bad, utf8("v")});
            } else if (field == 4) {
                list.add(new byte[][] {utf8("k"), bad});
            }
            outBytes("event.badUtf8." + field, n.runtimeEventLine(gate,
                    eventRaw(time, 1, module, code, list), now));
        }
        byte[] small = event("t", 1, "m", "c", "k", "v");
        outBytes("event.trailing", n.runtimeEventLine(gate,
                Arrays.copyOf(small, small.length + 1), now));
        for (int length = 0; length < small.length; length++) {
            outBytes("event.prefix." + length, n.runtimeEventLine(gate,
                    Arrays.copyOf(small, length), now));
        }

        n.runtimeEventSetLevel(gate, 0);
        outBytes("event.level.debug", n.runtimeEventLine(gate,
                event("t", 0, "m", "c"), now));
        n.runtimeEventSetLevel(gate, 3);
        outBytes("event.level.errorFiltered", n.runtimeEventLine(gate,
                event("t", 2, "m", "c"), now));
        outBytes("event.level.errorPassed", n.runtimeEventLine(gate,
                event("t", 3, "m", "c"), now));
        n.runtimeEventSetLevel(gate, 99);
        outBytes("event.level.invalidFallbackInfo", n.runtimeEventLine(gate,
                event("t", 1, "m", "c"), now));
        outBytes("event.level.invalidFallbackWarn", n.runtimeEventLine(gate,
                event("t", 2, "m", "c"), now));
        n.runtimeEventSetLevel(gate, -5);
        outBytes("event.level.negativeFallback", n.runtimeEventLine(gate,
                event("t", 1, "m", "c"), now));
        n.runtimeEventFree(gate);
        outBytes("event.freed.line", n.runtimeEventLine(gate, basic, now));
        n.runtimeEventSetLevel(gate, 0);
        n.runtimeEventFree(gate);

        long filteredGate = n.runtimeEventNew(2, 5000);
        outBytes("event.filtered.valid", n.runtimeEventLine(filteredGate,
                event("t", 1, "m", "c", "k", "v"), now));
        outBytes("event.filtered.badUtf8Field", n.runtimeEventLine(filteredGate,
                eventRaw(utf8("t"), 1, utf8("m"), utf8("c"),
                        List.<byte[][]>of(new byte[][] {utf8("k"),
                                new byte[] {(byte) 0xFF}})), now));
        outBytes("event.filtered.trailing", n.runtimeEventLine(filteredGate,
                Arrays.copyOf(event("t", 1, "m", "c", "k", "v"),
                        event("t", 1, "m", "c", "k", "v").length + 1), now));
        n.runtimeEventFree(filteredGate);

        long dedup = n.runtimeEventNew(0, 5000);
        byte[] repeated = event("t", 1, "net", "dial.fail");
        outLong("event.dedup.0", nowMillis(n, dedup, repeated, 1000));
        outBytes("event.dedup.1", n.runtimeEventLine(dedup, repeated, 2000));
        outBytes("event.dedup.2", n.runtimeEventLine(dedup, repeated, 5999));
        outBytes("event.dedup.3", n.runtimeEventLine(dedup, repeated, 6000));
        outBytes("event.dedup.4", n.runtimeEventLine(dedup, repeated, 11000));
        outBytes("event.dedup.otherValue", n.runtimeEventLine(dedup,
                event("t", 1, "net", "dial.fail", "k", "v"), 11000));
        outBytes("event.dedup.otherCode", n.runtimeEventLine(dedup,
                event("t", 1, "net", "dial.ok"), 11000));
        outBytes("event.dedup.otherModule", n.runtimeEventLine(dedup,
                event("t", 1, "dns", "dial.fail"), 11000));
        outBytes("event.dedup.otherLevelSameKey", n.runtimeEventLine(dedup,
                event("t", 2, "net", "dial.fail"), 12000));
        n.runtimeEventFree(dedup);

        long zeroWindow = n.runtimeEventNew(0, 0);
        outBytes("event.dedup.zero1", n.runtimeEventLine(zeroWindow, repeated, 1000));
        outBytes("event.dedup.zero2", n.runtimeEventLine(zeroWindow, repeated, 1000));
        n.runtimeEventFree(zeroWindow);

        long negativeWindow = n.runtimeEventNew(0, -100);
        outBytes("event.dedup.negative1", n.runtimeEventLine(negativeWindow, repeated, 1000));
        outBytes("event.dedup.negative2", n.runtimeEventLine(negativeWindow, repeated, 1000));
        n.runtimeEventFree(negativeWindow);

        long filteredDedup = n.runtimeEventNew(2, 5000);
        outBytes("event.dedup.filteredInfo", n.runtimeEventLine(filteredDedup,
                event("t", 1, "net", "dial.fail"), 1000));
        outBytes("event.dedup.warnFirst", n.runtimeEventLine(filteredDedup,
                event("t", 2, "net", "dial.fail"), 1000));
        outBytes("event.dedup.filteredInfoAgain", n.runtimeEventLine(filteredDedup,
                event("t", 1, "net", "dial.fail"), 2000));
        n.runtimeEventSetLevel(filteredDedup, 0);
        outBytes("event.dedup.infoAfterLevelDrop", n.runtimeEventLine(filteredDedup,
                event("t", 1, "net", "dial.fail"), 3000));
        outBytes("event.dedup.infoLater", n.runtimeEventLine(filteredDedup,
                event("t", 1, "net", "dial.fail"), 6000));
        n.runtimeEventFree(filteredDedup);

        long prune = n.runtimeEventNew(1, 10000);
        for (int index = 0; index < 1024; index++) {
            byte[] line = n.runtimeEventLine(prune,
                    event("t", 1, "m", "c", "i", Integer.toString(index)), index);
            if (line == null) {
                outBytes("event.prune.null", null);
            }
        }
        outBytes("event.prune.overflowEntry", n.runtimeEventLine(prune,
                event("t", 1, "m", "c", "i", "1024"), 1024));
        outBytes("event.prune.evictedFirst", n.runtimeEventLine(prune,
                event("t", 1, "m", "c", "i", "0"), 1025));
        outBytes("event.prune.evictedSecond", n.runtimeEventLine(prune,
                event("t", 1, "m", "c", "i", "1"), 1025));
        outBytes("event.prune.kept", n.runtimeEventLine(prune,
                event("t", 1, "m", "c", "i", "2"), 1025));
        n.runtimeEventFree(prune);
    }

    private static long nowMillis(LogNative n, long gate, byte[] event, long now) {
        byte[] answer = n.runtimeEventLine(gate, event, now);
        return answer != null && answer.length > 0 && answer[0] == 1 ? 1 : 0;
    }

    private static void capture(LogNative n) {
        outBytes("capture.plan.none", n.capturePlan(0, 0, 0));
        outBytes("capture.plan.pid", n.capturePlan(4242, 0, 0));
        outBytes("capture.plan.uid", n.capturePlan(0, 10123, 0));
        outBytes("capture.plan.both", n.capturePlan(4242, 10123, 0));
        outBytes("capture.plan.negative", n.capturePlan(-1, -1, 0));
        outBytes("capture.plan.detailed", n.capturePlan(4242, 10123, 1));
        outBytes("capture.plan.detailed2", n.capturePlan(0, 0, 2));
        outBytes("capture.plan.extreme", n.capturePlan(Integer.MIN_VALUE, Integer.MAX_VALUE, 0));

        long session = n.captureSessionNew();
        outCreated("capture.session.new", session);
        outBytes("capture.line.hello", n.captureLine(session, pack(out -> {
            writeString(out, "hello");
        })));
        outBytes("capture.line.empty", n.captureLine(session, pack(out -> {
            writeString(out, "");
        })));
        outBytes("capture.line.unicode", n.captureLine(session, pack(out -> {
            writeString(out, "ÄÖÜ");
        })));
        outBytes("capture.line.emoji", n.captureLine(session, pack(out -> {
            writeString(out, "😀😀");
        })));
        outBytes("capture.line.controls", n.captureLine(session, pack(out -> {
            writeString(out, "a\nb\r\n\u0000");
        })));
        outBytes("capture.line.null", n.captureLine(session, null));
        outBytes("capture.line.emptyPayload", n.captureLine(session, new byte[0]));
        byte[] small = pack(out -> writeString(out, "abc"));
        outBytes("capture.line.trailing", n.captureLine(session,
                Arrays.copyOf(small, small.length + 1)));
        byte[] badUtf8 = pack(out -> writeRaw(out, new byte[] {(byte) 0xFF}));
        outBytes("capture.line.badUtf8", n.captureLine(session, badUtf8));
        for (int length = 0; length < small.length; length++) {
            outBytes("capture.line.prefix." + length, n.captureLine(session,
                    Arrays.copyOf(small, length)));
        }
        outBytes("capture.line.missing", n.captureLine(0, small));

        long rotate = n.captureSessionNew();
        byte[] chunk = new byte[1_000_000];
        Arrays.fill(chunk, (byte) 'x');
        byte[] chunkPayload = pack(out -> writeRaw(out, chunk));
        outBytes("capture.rotate.1", n.captureLine(rotate, chunkPayload));
        outBytes("capture.rotate.2", n.captureLine(rotate, chunkPayload));
        byte[] rest = new byte[97_148];
        Arrays.fill(rest, (byte) 'y');
        byte[] restPayload = pack(out -> writeRaw(out, rest));
        outBytes("capture.rotate.3", n.captureLine(rotate, restPayload));
        outBytes("capture.rotate.4", n.captureLine(rotate, small));
        outBytes("capture.rotate.5", n.captureLine(rotate, small));
        n.captureSessionFree(rotate);
        outBytes("capture.freed.line", n.captureLine(rotate, small));
        n.captureSessionFree(rotate);

        n.captureSessionFree(session);
        outBytes("capture.session.freed", n.captureLine(session, small));
        n.captureSessionFree(0);
        n.captureSessionFree(-1);
    }

    private static void store(LogNative n) {
        outBytes("store.index.empty", n.storeIndex(storeIndexPayload(List.of())));
        List<byte[]> entries = List.of(
                storeFile("runtime-20260101-000000.log", 10, 100),
                storeFile(".capture", 99, 1),
                storeFile("runtime-20260103-000000.log", 30, 100),
                storeFile("notes.txt", 50, 1),
                storeFile("runtime-20260102-000000.log", 20, 100),
                storeFile("x.LOG", 40, 1),
                storeFile(".log", 5, 2),
                storeFile("Ä.log", 25, 3));
        outBytes("store.index.mixed", n.storeIndex(storeIndexPayload(entries)));
        List<byte[]> ties = List.of(
                storeFile("a.log", 7, 1),
                storeFile("b.log", 7, 2),
                storeFile("c.log", 7, 3),
                storeFile("d.log", 8, 4),
                storeFile("e.log", 6, 5));
        outBytes("store.index.ties", n.storeIndex(storeIndexPayload(ties)));
        List<byte[]> negatives = List.of(
                storeFile("min.log", Long.MIN_VALUE, -5),
                storeFile("max.log", Long.MAX_VALUE, Long.MAX_VALUE),
                storeFile("zero.log", 0, 0));
        outBytes("store.index.extremes", n.storeIndex(storeIndexPayload(negatives)));
        outBytes("store.index.null", n.storeIndex(null));
        outBytes("store.index.emptyPayload", n.storeIndex(new byte[0]));
        byte[] indexSmall = storeIndexPayload(List.of(storeFile("a.log", 1, 2)));
        outBytes("store.index.trailing",
                n.storeIndex(Arrays.copyOf(indexSmall, indexSmall.length + 1)));
        for (int length = 0; length < indexSmall.length; length++) {
            outBytes("store.index.prefix." + length,
                    n.storeIndex(Arrays.copyOf(indexSmall, length)));
        }
        outBytes("store.index.badUtf8", n.storeIndex(storeIndexPayload(
                List.of(storeFile(new byte[] {(byte) 0xFF}, 1, 2)))));

        outBytes("store.doc.none", n.storeDocument(storeDocumentPayload(List.of(), utf8(""),
                utf8("2026-01-02 03:04:05"))));
        outBytes("store.doc.crashOnly", n.storeDocument(storeDocumentPayload(List.of(),
                utf8("*** *** ***\npid: 1\n\n\n"), utf8("2026-01-02 03:04:05"))));
        outBytes("store.doc.sectionOnly", n.storeDocument(storeDocumentPayload(
                List.of(section("runtime.log", true, "only")), utf8(""),
                utf8("stamp"))));
        List<byte[]> sections = List.of(
                section("runtime-20260101-000000.log", true, "first\nline"),
                section("runtime-20260102-000000.log", false, null),
                section("ÄÖÜ.log", true, "ünïcode 内容"));
        outBytes("store.doc.full", n.storeDocument(storeDocumentPayload(sections,
                utf8("*** *** ***\npid: 1\n"), utf8("2026-01-02 03:04:05"))));
        outBytes("store.doc.emptyContent", n.storeDocument(storeDocumentPayload(
                List.of(section("empty.log", true, "")), utf8(""), utf8(""))));
        outBytes("store.doc.newlinesCrash", n.storeDocument(storeDocumentPayload(
                List.of(section("a.log", true, "body")), utf8("line1\nline2\n\n"),
                utf8("t"))));
        byte[] longContent = new byte[70_000];
        Arrays.fill(longContent, (byte) 'a');
        outBytes("store.doc.long", n.storeDocument(storeDocumentPayload(
                List.of(section(utf8("long.log"), 1, longContent)), utf8(""),
                utf8("stamp"))));
        outBytes("store.doc.badPresence", n.storeDocument(pack(out -> {
            out.writeInt(1);
            writeString(out, "a");
            out.writeByte(2);
            writeString(out, "");
            writeString(out, "stamp");
        })));
        outBytes("store.doc.null", n.storeDocument(null));
        outBytes("store.doc.emptyPayload", n.storeDocument(new byte[0]));
        byte[] docSmall = storeDocumentPayload(
                List.of(section("a.log", true, "body")), utf8("crash"), utf8("stamp"));
        outBytes("store.doc.trailing",
                n.storeDocument(Arrays.copyOf(docSmall, docSmall.length + 1)));
        for (int length = 0; length < docSmall.length; length++) {
            outBytes("store.doc.prefix." + length,
                    n.storeDocument(Arrays.copyOf(docSmall, length)));
        }
        outBytes("store.doc.badUtf8", n.storeDocument(storeDocumentPayload(
                List.of(section(new byte[] {(byte) 0xFF}, 1, utf8("x"))), utf8(""),
                utf8("stamp"))));
        outBytes("store.doc.badUtf8Crash", n.storeDocument(storeDocumentPayload(
                List.of(section("a.log", true, "x")), new byte[] {(byte) 0xFF},
                utf8("stamp"))));
    }

    private static void mirror(LogNative n) {
        outBytes("mirror.layout", n.mirrorLayout());
        outBytes("mirror.rows.empty", n.mirrorRows(mirrorPayload(List.of())));
        outBytes("mirror.rows.one", n.mirrorRows(mirrorPayload(
                List.of(mirrorEntry("key1", "Example.COM")))));
        List<byte[]> many = List.of(
                mirrorEntry("k1", "a.test"),
                mirrorEntry(utf8("键"), utf8("ÄÖÜ.test"), 28, 1, -1, 0, Long.MAX_VALUE,
                        Long.MIN_VALUE, 3600, 512),
                mirrorEntry("", ""));
        outBytes("mirror.rows.many", n.mirrorRows(mirrorPayload(many)));
        outBytes("mirror.rows.null", n.mirrorRows(null));
        outBytes("mirror.rows.emptyPayload", n.mirrorRows(new byte[0]));
        byte[] small = mirrorPayload(List.of(mirrorEntry("k", "q")));
        outBytes("mirror.rows.trailing",
                n.mirrorRows(Arrays.copyOf(small, small.length + 1)));
        for (int length = 0; length < small.length; length++) {
            outBytes("mirror.rows.prefix." + length,
                    n.mirrorRows(Arrays.copyOf(small, length)));
        }
        outBytes("mirror.rows.badUtf8", n.mirrorRows(mirrorPayload(
                List.of(mirrorEntry(new byte[] {(byte) 0xFF}, utf8("q"), 1, 1, 1_000, 301_000,
                        2_000, 7, 300, 45)))));
    }
}

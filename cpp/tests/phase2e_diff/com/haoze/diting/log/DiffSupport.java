package com.haoze.diting.log;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

final class DiffSupport {
    private DiffSupport() {}

    interface Pack {
        void write(DataOutputStream out) throws IOException;
    }

    static byte[] pack(Pack pack) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(128);
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            pack.write(out);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        return buffer.toByteArray();
    }

    static void writeString(DataOutputStream out, String value) throws IOException {
        writeRaw(out, value.getBytes(StandardCharsets.UTF_8));
    }

    static void writeRaw(DataOutputStream out, byte[] value) throws IOException {
        out.writeInt(value.length);
        out.write(value);
    }

    static void writeBlob(DataOutputStream out, byte[] value) throws IOException {
        writeRaw(out, value);
    }

    static byte[] utf8(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    static void outBytes(String label, byte[] value) {
        if (value == null) {
            System.out.println(label + "=null");
        } else {
            System.out.println(label + "=b64:" + Base64.getEncoder().encodeToString(value));
        }
    }

    static void outLong(String label, long value) {
        System.out.println(label + "=" + value);
    }

    static void outInt(String label, int value) {
        System.out.println(label + "=" + value);
    }

    static void outBool(String label, boolean value) {
        System.out.println(label + "=" + value);
    }

    static void outText(String label, String value) {
        System.out.println(label + "=" + (value == null ? "<null>" : value));
    }

    static void outCreated(String label, long handle) {
        System.out.println(label + "=" + (handle != 0));
    }

    static byte[] dnsRow(
            long timestamp,
            byte[] domain,
            int queryType,
            int blocked,
            byte[] blockedBy,
            byte[] error,
            int cached,
            byte[] app,
            byte[] resolved,
            long elapsedMs,
            long ttl,
            byte[] clientIp,
            byte[] clientName,
            byte[] protocol,
            byte[] upstreamProvider,
            byte[] rcode,
            byte[] cacheHit) {
        return pack(out -> {
            out.writeLong(timestamp);
            writeRaw(out, domain);
            out.writeInt(queryType);
            out.writeByte(blocked);
            writeRaw(out, blockedBy);
            writeRaw(out, error);
            out.writeByte(cached);
            writeRaw(out, app);
            writeRaw(out, resolved);
            out.writeLong(elapsedMs);
            out.writeLong(ttl);
            writeRaw(out, clientIp);
            writeRaw(out, clientName);
            writeRaw(out, protocol);
            writeRaw(out, upstreamProvider);
            writeRaw(out, rcode);
            writeRaw(out, cacheHit);
        });
    }

    static byte[] dnsRow(String domain) {
        return dnsRow(0, utf8(domain), 1, 0, utf8(""), utf8(""), 0, utf8(""), utf8(""), 0, 0,
                utf8(""), utf8(""), utf8(""), utf8(""), utf8(""), utf8(""));
    }

    static byte[] dnsBatch(List<byte[]> rows) {
        return pack(out -> {
            out.writeInt(rows.size());
            for (byte[] row : rows) {
                out.write(row);
            }
        });
    }

    static byte[] httpRow(
            byte[] packageName, byte[] authority, byte[] protocol, byte[] outcome, byte[] rule) {
        return pack(out -> {
            writeRaw(out, packageName);
            writeRaw(out, authority);
            writeRaw(out, protocol);
            writeRaw(out, outcome);
            writeRaw(out, rule);
        });
    }

    static byte[] httpRow(String packageName, String authority, String protocol, String outcome,
            String rule) {
        return httpRow(utf8(packageName), utf8(authority), utf8(protocol), utf8(outcome),
                utf8(rule));
    }

    static byte[] httpBatch(List<byte[]> rows) {
        return pack(out -> {
            out.writeInt(rows.size());
            for (byte[] row : rows) {
                out.write(row);
            }
        });
    }

    static byte[] raceRow(
            byte[] queryName,
            int queryType,
            byte[] strategy,
            int providerCount,
            int success,
            long elapsedMs,
            byte[] selectedProvider,
            long selectedElapsed,
            byte[] winnerProvider,
            long winnerElapsed,
            int fallbackUsed,
            int fallbackSuccess,
            byte[] errorMessage) {
        return pack(out -> {
            writeRaw(out, queryName);
            out.writeInt(queryType);
            writeRaw(out, strategy);
            out.writeInt(providerCount);
            out.writeByte(success);
            out.writeLong(elapsedMs);
            writeRaw(out, selectedProvider);
            out.writeLong(selectedElapsed);
            writeRaw(out, winnerProvider);
            out.writeLong(winnerElapsed);
            out.writeByte(fallbackUsed);
            out.writeByte(fallbackSuccess);
            writeRaw(out, errorMessage);
        });
    }

    static byte[] raceRow(String queryName) {
        return raceRow(utf8(queryName), 28, utf8("smart_prediction"), 3, 1, 40, utf8("p1"), 0,
                utf8(""), 12, 0, 0, utf8(""));
    }

    static byte[] raceBatch(List<byte[]> rows) {
        return pack(out -> {
            out.writeInt(rows.size());
            for (byte[] row : rows) {
                out.write(row);
            }
        });
    }

    static byte[] bootstrapRow(
            byte[] ipId, byte[] ipName, byte[] ip, byte[] host, int success, long elapsedMs,
            int fallbackUsed, byte[] errorMessage) {
        return pack(out -> {
            writeRaw(out, ipId);
            writeRaw(out, ipName);
            writeRaw(out, ip);
            writeRaw(out, host);
            out.writeByte(success);
            out.writeLong(elapsedMs);
            out.writeByte(fallbackUsed);
            writeRaw(out, errorMessage);
        });
    }

    static byte[] bootstrapRow(String host) {
        return bootstrapRow(utf8(""), utf8("Cloudflare"), utf8("1.1.1.1"), utf8(host), 1, 7, 0,
                utf8(""));
    }

    static byte[] bootstrapBatch(List<byte[]> rows) {
        return pack(out -> {
            out.writeInt(rows.size());
            for (byte[] row : rows) {
                out.write(row);
            }
        });
    }

    static byte[] retentionPayload(int logPresent, int logValue, int trafficPresent,
            int trafficValue, long nowMs) {
        return pack(out -> {
            out.writeByte(logPresent);
            out.writeInt(logValue);
            out.writeByte(trafficPresent);
            out.writeInt(trafficValue);
            out.writeLong(nowMs);
        });
    }

    static byte[] crashPayload(byte[] packageName, List<byte[]> lines) {
        return pack(out -> {
            writeRaw(out, packageName);
            out.writeInt(lines.size());
            for (byte[] line : lines) {
                writeRaw(out, line);
            }
        });
    }

    static byte[] queueRow(byte[] row) {
        return pack(out -> writeBlob(out, row));
    }

    static byte[] queueRows(List<byte[]> rows) {
        return pack(out -> {
            out.writeInt(rows.size());
            for (byte[] row : rows) {
                writeBlob(out, row);
            }
        });
    }

    static byte[] eventRow(byte[] time, int level, byte[] module, byte[] code,
            List<byte[][]> fields) {
        return pack(out -> {
            writeRaw(out, time);
            out.writeByte(level);
            writeRaw(out, module);
            writeRaw(out, code);
            out.writeInt(fields.size());
            for (byte[][] field : fields) {
                writeRaw(out, field[0]);
                writeRaw(out, field[1]);
            }
        });
    }

    static byte[] eventRow(String time, int level, String module, String code, String key,
            String value) {
        List<byte[][]> fields = new ArrayList<>();
        if (key != null) {
            fields.add(new byte[][] {utf8(key), utf8(value)});
        }
        return eventRow(utf8(time), level, utf8(module), utf8(code), fields);
    }

    static byte[] flowKey(long protocol, byte[] localIp, long localPort, byte[] remoteIp,
            long remotePort) {
        return pack(out -> {
            out.writeLong(protocol);
            writeRaw(out, localIp);
            out.writeLong(localPort);
            writeRaw(out, remoteIp);
            out.writeLong(remotePort);
        });
    }

    static byte[] flowKey(long localPort) {
        return flowKey(6, utf8("10.0.0.2"), localPort, utf8("1.2.3.4"), 443);
    }

    static byte[] tickRow(int uid, long tx, long rx, byte[] pkg) {
        return pack(out -> {
            out.writeInt(uid);
            out.writeLong(tx);
            out.writeLong(rx);
            writeRaw(out, pkg);
        });
    }

    static byte[] tickPayload(byte[] date, List<byte[]> rows) {
        return pack(out -> {
            writeRaw(out, date);
            out.writeInt(rows.size());
            for (byte[] row : rows) {
                out.write(row);
            }
        });
    }

    static byte[] tickPayload(String date, List<byte[]> rows) {
        return tickPayload(utf8(date), rows);
    }

    static byte[] tickRow(int uid, long tx, long rx, String pkg) {
        return tickRow(uid, tx, rx, utf8(pkg));
    }

    static byte[] healthDropped(int rows, int reasonTag, byte[] table) {
        return pack(out -> {
            out.writeInt(rows);
            out.writeByte(reasonTag);
            writeRaw(out, table);
        });
    }

    static byte[] storeFile(byte[] name, long lastModified, long length) {
        return pack(out -> {
            writeRaw(out, name);
            out.writeLong(lastModified);
            out.writeLong(length);
        });
    }

    static byte[] storeFile(String name, long lastModified, long length) {
        return storeFile(utf8(name), lastModified, length);
    }

    static byte[] storeIndexPayload(List<byte[]> files) {
        return pack(out -> {
            out.writeInt(files.size());
            for (byte[] file : files) {
                out.write(file);
            }
        });
    }

    static byte[] section(byte[] name, Integer presence, byte[] content) {
        return pack(out -> {
            writeRaw(out, name);
            if (presence == null) {
                return;
            }
            out.writeByte(presence);
            if (presence == 1 && content != null) {
                writeRaw(out, content);
            }
        });
    }

    static byte[] section(String name, boolean present, String content) {
        return section(utf8(name), present ? 1 : 0, present ? utf8(content) : null);
    }

    static byte[] storeDocumentPayload(List<byte[]> sections, byte[] crash, byte[] exportedAt) {
        return pack(out -> {
            out.writeInt(sections.size());
            for (byte[] section : sections) {
                out.write(section);
            }
            writeRaw(out, crash);
            writeRaw(out, exportedAt);
        });
    }

    static byte[] mirrorEntry(byte[] key, byte[] queryName, int queryType, int queryClass,
            long createdAt, long expiresAt, long lastHitAt, long hitCount, long originalTtl,
            int responseSize) {
        return pack(out -> {
            writeRaw(out, key);
            writeRaw(out, queryName);
            out.writeInt(queryType);
            out.writeInt(queryClass);
            out.writeLong(createdAt);
            out.writeLong(expiresAt);
            out.writeLong(lastHitAt);
            out.writeLong(hitCount);
            out.writeLong(originalTtl);
            out.writeInt(responseSize);
        });
    }

    static byte[] mirrorEntry(String key, String queryName) {
        return mirrorEntry(utf8(key), utf8(queryName), 1, 1, 1_000, 301_000, 2_000, 7, 300, 45);
    }

    static byte[] mirrorPayload(List<byte[]> entries) {
        return pack(out -> {
            out.writeInt(entries.size());
            for (byte[] entry : entries) {
                out.write(entry);
            }
        });
    }

    static byte[] readBlob(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > in.available()) {
            throw new IOException("bad blob length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return bytes;
    }

    static byte[] canonicalTrafficTake(byte[] payload) {
        if (payload == null) {
            return null;
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int bucketCount = in.readInt();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(payload.length);
            DataOutputStream out = new DataOutputStream(buffer);
            out.writeInt(bucketCount);
            for (int bucket = 0; bucket < bucketCount; bucket++) {
                byte[] date = readBlob(in);
                int rowCount = in.readInt();
                List<Object[]> rows = new ArrayList<>();
                for (int row = 0; row < rowCount; row++) {
                    byte[] pkg = readBlob(in);
                    long tx = in.readLong();
                    long rx = in.readLong();
                    rows.add(new Object[] {pkg, tx, rx});
                }
                rows.sort(Comparator.comparing(item -> (byte[]) item[0],
                        DiffSupport::compareUnsigned));
                out.writeInt(date.length);
                out.write(date);
                out.writeInt(rowCount);
                for (Object[] row : rows) {
                    byte[] pkg = (byte[]) row[0];
                    out.writeInt(pkg.length);
                    out.write(pkg);
                    out.writeLong((Long) row[1]);
                    out.writeLong((Long) row[2]);
                }
            }
            if (in.available() != 0) {
                throw new IOException("trailing bytes");
            }
            return buffer.toByteArray();
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    static int compareUnsigned(byte[] left, byte[] right) {
        int length = Math.min(left.length, right.length);
        for (int index = 0; index < length; index++) {
            int a = left[index] & 0xFF;
            int b = right[index] & 0xFF;
            if (a != b) {
                return Integer.compare(a, b);
            }
        }
        return Integer.compare(left.length, right.length);
    }
}

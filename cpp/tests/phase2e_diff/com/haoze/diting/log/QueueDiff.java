package com.haoze.diting.log;

import static com.haoze.diting.log.DiffSupport.*;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

final class QueueDiff {
    private QueueDiff() {}

    static void run(LogNative n, long now) {
        for (int tag : new int[] {-1, 2, 255, 256, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            outCreated("queue.invalidTag." + tag, n.queueNew(tag));
        }
        logTable(n, now);
        httpTable(n, now);
        backoff(n);
        malformed(n);
    }

    private static String summarizeTake(byte[] payload) {
        if (payload == null) {
            return "null";
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int present = in.readUnsignedByte();
            if (present == 0) {
                return "absent:" + in.available();
            }
            int count = in.readInt();
            byte[] first = null;
            byte[] last = null;
            for (int index = 0; index < count; index++) {
                byte[] row = readBlob(in);
                if (index == 0) {
                    first = row;
                }
                last = row;
            }
            if (in.available() != 0) {
                return "trailing:" + in.available();
            }
            Base64.Encoder encoder = Base64.getEncoder();
            return "count=" + count + " first=" + encoder.encodeToString(first) + " last="
                    + encoder.encodeToString(last);
        } catch (IOException error) {
            return "error:" + error.getMessage();
        }
    }

    private static byte[] rowBytes(String value) {
        return utf8(value);
    }

    private static void logTable(LogNative n, long now) {
        long queue = n.queueNew(0);
        outCreated("queue.log.new", queue);
        outInt("queue.log.initialPending", n.queuePendingLen(queue));
        outBool("queue.log.initialClosed", n.queueIsClosed(queue));
        outBytes("queue.log.takeEmpty", n.queueTake(queue));
        outBytes("queue.log.submit.a", n.queueSubmit(queue, queueRow(rowBytes("a")), now));
        outInt("queue.log.pending1", n.queuePendingLen(queue));
        outBytes("queue.log.submit.b", n.queueSubmit(queue, queueRow(rowBytes("b")), now));
        outBytes("queue.log.take.ab", n.queueTake(queue));
        outBytes("queue.log.take.empty", n.queueTake(queue));

        List<byte[]> fill = new ArrayList<>();
        for (int index = 0; index < 199; index++) {
            fill.add(rowBytes("r" + index));
        }
        outBytes("queue.log.submitMany.199", n.queueSubmitMany(queue, queueRows(fill), now));
        outInt("queue.log.pending200", n.queuePendingLen(queue));
        outBytes("queue.log.submit.last", n.queueSubmit(queue, queueRow(rowBytes("last")), now));
        outInt("queue.log.pending201", n.queuePendingLen(queue));
        outBytes("queue.log.take.201", n.queueTake(queue));
        outInt("queue.log.pendingAfterTake", n.queuePendingLen(queue));

        List<byte[]> sixHundred = new ArrayList<>();
        for (int index = 0; index < 600; index++) {
            sixHundred.add(rowBytes("n" + index));
        }
        outBytes("queue.log.submitMany.600", n.queueSubmitMany(queue, queueRows(sixHundred), now));
        byte[] firstChunk = n.queueTake(queue);
        outText("queue.log.take.firstChunk", summarizeTake(firstChunk));
        byte[] secondChunk = n.queueTake(queue);
        outText("queue.log.take.secondChunk", summarizeTake(secondChunk));
        outBytes("queue.log.take.emptyAgain", n.queueTake(queue));
        outInt("queue.log.pendingAfterChunks", n.queuePendingLen(queue));

        outBytes("queue.log.submitMany.empty",
                n.queueSubmitMany(queue, queueRows(List.of()), now));
        outBytes("queue.log.submit.a2", n.queueSubmit(queue, queueRow(rowBytes("a2")), now));
        outBytes("queue.log.submit.b2", n.queueSubmit(queue, queueRow(rowBytes("b2")), now));
        n.queueMarkClosed(queue);
        outBool("queue.log.closed", n.queueIsClosed(queue));
        outBytes("queue.log.closed.submit",
                n.queueSubmit(queue, queueRow(rowBytes("refused")), now));
        outBytes("queue.log.closed.submitMany",
                n.queueSubmitMany(queue, queueRows(List.of(rowBytes("refused"))), now));
        outBytes("queue.log.closed.submitManyEmpty",
                n.queueSubmitMany(queue, queueRows(List.of()), now));
        outInt("queue.log.closed.pending", n.queuePendingLen(queue));
        outBytes("queue.log.closed.take", n.queueTake(queue));
        outInt("queue.log.closed.pendingAfterTake", n.queuePendingLen(queue));
        outBytes("queue.log.closed.requeue", n.queueTake(queue));
        outInt("queue.log.closed.requeueResult", n.queueRequeue(queue, queueRows(
                List.of(rowBytes("x"), rowBytes("y")))));
        outInt("queue.log.closed.pendingAfterRequeue", n.queuePendingLen(queue));
        outBytes("queue.log.closed.takeRequeued", n.queueTake(queue));
        outBytes("queue.log.closed.submit2", n.queueSubmit(queue, queueRow(rowBytes("z")), now));
        outBytes("queue.log.closed.submit3", n.queueSubmit(queue, queueRow(rowBytes("w")), now));
        outInt("queue.log.close", n.queueClose(queue));
        outBool("queue.log.closedAfterClose", n.queueIsClosed(queue));
        outInt("queue.log.pendingAfterClose", n.queuePendingLen(queue));
        outInt("queue.log.closeAgain", n.queueClose(queue));
        outBytes("queue.log.takeAfterClose", n.queueTake(queue));

        long closeQueue = n.queueNew(0);
        n.queueSubmit(closeQueue, queueRow(rowBytes("c1")), now);
        n.queueSubmit(closeQueue, queueRow(rowBytes("c2")), now);
        outInt("queue.log.closeTail", n.queueClose(closeQueue));
        outInt("queue.log.closeTailAgain", n.queueClose(closeQueue));
        n.queueFree(closeQueue);

        long requeueQueue = n.queueNew(0);
        n.queueSubmit(requeueQueue, queueRow(rowBytes("a")), now);
        n.queueSubmit(requeueQueue, queueRow(rowBytes("b")), now);
        byte[] batch = n.queueTake(requeueQueue);
        n.queueSubmit(requeueQueue, queueRow(rowBytes("c")), now);
        outInt("queue.log.requeue.back", n.queueRequeue(requeueQueue,
                queueRows(List.of(rowBytes("a"), rowBytes("b")))));
        outBytes("queue.log.requeue.take", n.queueTake(requeueQueue));
        outInt("queue.log.requeue.empty", n.queueRequeue(requeueQueue,
                queueRows(List.of())));
        outBytes("queue.log.requeue.afterEmpty", n.queueTake(requeueQueue));
        outBytes("queue.log.take.unusedBatch", batch);
        n.queueFree(requeueQueue);
        n.queueFree(queue);
    }

    private static void httpTable(LogNative n, long now) {
        long queue = n.queueNew(1);
        outCreated("queue.http.new", queue);
        outBytes("queue.http.submit.1", n.queueSubmit(queue, queueRow(rowBytes("1")), now));
        for (int index = 2; index <= 10; index++) {
            outBytes("queue.http.submit." + index,
                    n.queueSubmit(queue, queueRow(rowBytes(Integer.toString(index))), now));
        }
        outInt("queue.http.pending10", n.queuePendingLen(queue));
        outBytes("queue.http.take10", n.queueTake(queue));

        List<byte[]> fiveThousand = new ArrayList<>();
        for (int index = 0; index < 5000; index++) {
            fiveThousand.add(rowBytes(Integer.toString(index)));
        }
        outBytes("queue.http.submitMany.5000",
                n.queueSubmitMany(queue, queueRows(fiveThousand), now));
        outInt("queue.http.pending5000", n.queuePendingLen(queue));
        outBytes("queue.http.submit.newest",
                n.queueSubmit(queue, queueRow(rowBytes("newest")), now));
        outInt("queue.http.pendingAfterOverflow", n.queuePendingLen(queue));
        outText("queue.http.take.overflow", summarizeTake(n.queueTake(queue)));
        outInt("queue.http.pendingAfterTake", n.queuePendingLen(queue));

        outBytes("queue.http.requeue.full",
                n.queueSubmitMany(queue, queueRows(fiveThousand), now));
        List<byte[]> two = List.of(rowBytes("y"), rowBytes("z"));
        outInt("queue.http.requeue.overflow", n.queueRequeue(queue, queueRows(two)));
        outInt("queue.http.requeue.pending", n.queuePendingLen(queue));
        outText("queue.http.requeue.take", summarizeTake(n.queueTake(queue)));
        n.queueFree(queue);

        long httpMissing = n.queueNew(1);
        outBool("queue.http.missing.initial", n.queueMissingLatched(httpMissing, 0));
        n.queueLatchMissing(httpMissing, 1000);
        outBool("queue.http.missing.afterLatch", n.queueMissingLatched(httpMissing, 1001));
        outBool("queue.http.missing.edge", n.queueMissingLatched(httpMissing, 2000));
        n.queueFree(httpMissing);

        long logMissing = n.queueNew(0);
        outBool("queue.log.missing.initial", n.queueMissingLatched(logMissing, 0));
        n.queueLatchMissing(logMissing, 1000);
        outBool("queue.log.missing.latched", n.queueMissingLatched(logMissing, 30999));
        outBool("queue.log.missing.expired", n.queueMissingLatched(logMissing, 31000));
        n.queueLatchMissing(logMissing, 0);
        outBool("queue.log.missing.relatched", n.queueMissingLatched(logMissing, 1));
        n.queueFree(logMissing);
    }

    private static void backoff(LogNative n) {
        long queue = n.queueNew(0);
        outLong("queue.backoff.1", n.queueBackoff(queue, 1000));
        outLong("queue.backoff.2", n.queueBackoff(queue, 2000));
        outLong("queue.backoff.3", n.queueBackoff(queue, 4000));
        outLong("queue.backoff.wait1", n.queueRetryWait(queue, 5000));
        outBool("queue.backoff.in1", n.queueInBackoff(queue, 7999));
        outBool("queue.backoff.out1", n.queueInBackoff(queue, 8000));
        long[] nows = {10000, 20000, 40000, 80000, 160000};
        for (int index = 0; index < nows.length; index++) {
            outLong("queue.backoff.next." + index, n.queueBackoff(queue, nows[index]));
        }
        outLong("queue.backoff.wait2", n.queueRetryWait(queue, 160000));
        outLong("queue.backoff.wait3", n.queueRetryWait(queue, 200000));
        outBool("queue.backoff.in2", n.queueInBackoff(queue, 189999));
        outBool("queue.backoff.out2", n.queueInBackoff(queue, 190000));
        n.queueResetBackoff(queue);
        outLong("queue.backoff.resetWait", n.queueRetryWait(queue, 160000));
        outBool("queue.backoff.resetIn", n.queueInBackoff(queue, 160000));
        outLong("queue.backoff.afterReset", n.queueBackoff(queue, 200000));
        n.queueFree(queue);

        long http = n.queueNew(1);
        outLong("queue.http.backoff.1", n.queueBackoff(http, 0));
        outLong("queue.http.backoff.2", n.queueBackoff(http, 0));
        outLong("queue.http.backoff.3", n.queueBackoff(http, 0));
        outLong("queue.http.backoff.4", n.queueBackoff(http, 0));
        outLong("queue.http.backoff.5", n.queueBackoff(http, 0));
        outLong("queue.http.backoff.6", n.queueBackoff(http, 0));
        outLong("queue.http.backoff.wait", n.queueRetryWait(http, 100));
        n.queueResetBackoff(http);
        outLong("queue.http.backoff.resetWait", n.queueRetryWait(http, 0));
        n.queueFree(http);
    }

    private static void malformed(LogNative n) {
        long queue = n.queueNew(0);
        outBytes("queue.bad.submitNull", n.queueSubmit(queue, null, 0));
        outBytes("queue.bad.submitEmpty", n.queueSubmit(queue, new byte[0], 0));
        outBytes("queue.bad.submitTrailing",
                n.queueSubmit(queue, Arrays.copyOf(queueRow(rowBytes("a")),
                        queueRow(rowBytes("a")).length + 1), 0));
        outBytes("queue.bad.submitShort",
                n.queueSubmit(queue, new byte[] {0, 0, 0}, 0));
        byte[] small = queueRow(rowBytes("prefix"));
        for (int length = 0; length < small.length; length++) {
            outBytes("queue.bad.submitPrefix." + length,
                    n.queueSubmit(queue, Arrays.copyOf(small, length), 0));
        }
        outBytes("queue.bad.submitManyNull", n.queueSubmitMany(queue, null, 0));
        outBytes("queue.bad.submitManyEmptyPayload", n.queueSubmitMany(queue, new byte[0], 0));
        byte[] rowsSmall = queueRows(List.of(rowBytes("p")));
        outBytes("queue.bad.submitManyTrailing",
                n.queueSubmitMany(queue, Arrays.copyOf(rowsSmall, rowsSmall.length + 1), 0));
        for (int length = 0; length < rowsSmall.length; length++) {
            outBytes("queue.bad.submitManyPrefix." + length,
                    n.queueSubmitMany(queue, Arrays.copyOf(rowsSmall, length), 0));
        }
        byte[] badLength = new byte[] {0, 0, 0, 1, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF,
                (byte) 0xFF};
        outBytes("queue.bad.submitManyBadLength", n.queueSubmitMany(queue, badLength, 0));
        outInt("queue.bad.requeueNull", n.queueRequeue(queue, null));
        outInt("queue.bad.requeueEmpty", n.queueRequeue(queue, new byte[0]));
        outInt("queue.bad.requeueTrailing",
                n.queueRequeue(queue, Arrays.copyOf(rowsSmall, rowsSmall.length + 1)));
        outInt("queue.bad.requeueBadLength", n.queueRequeue(queue, badLength));
        for (int length = 0; length < rowsSmall.length; length++) {
            outInt("queue.bad.requeuePrefix." + length,
                    n.queueRequeue(queue, Arrays.copyOf(rowsSmall, length)));
        }
        outInt("queue.bad.pending", n.queuePendingLen(queue));
        outBytes("queue.bad.take", n.queueTake(queue));

        outBytes("queue.missing.submit", n.queueSubmit(0, queueRow(rowBytes("a")), 0));
        outBytes("queue.missing.submitMany",
                n.queueSubmitMany(0, queueRows(List.of(rowBytes("a"))), 0));
        outBytes("queue.missing.take", n.queueTake(0));
        outInt("queue.missing.requeue", n.queueRequeue(0, queueRows(List.of(rowBytes("a")))));
        outLong("queue.missing.backoff", n.queueBackoff(0, 1000));
        n.queueResetBackoff(0);
        outLong("queue.missing.retryWait", n.queueRetryWait(0, 1000));
        outBool("queue.missing.inBackoff", n.queueInBackoff(0, 1000));
        outBool("queue.missing.latched", n.queueMissingLatched(0, 1000));
        n.queueLatchMissing(0, 1000);
        n.queueMarkClosed(0);
        outBool("queue.missing.isClosed", n.queueIsClosed(0));
        outInt("queue.missing.close", n.queueClose(0));
        outInt("queue.missing.pending", n.queuePendingLen(0));
        n.queueFree(0);
        n.queueFree(-1);

        n.queueFree(queue);
        outBytes("queue.freed.submit", n.queueSubmit(queue, queueRow(rowBytes("a")), 0));
        outBytes("queue.freed.submitMany",
                n.queueSubmitMany(queue, queueRows(List.of(rowBytes("a"))), 0));
        outBytes("queue.freed.take", n.queueTake(queue));
        outInt("queue.freed.requeue", n.queueRequeue(queue, queueRows(List.of(rowBytes("a")))));
        outLong("queue.freed.backoff", n.queueBackoff(queue, 1000));
        outLong("queue.freed.retryWait", n.queueRetryWait(queue, 1000));
        outBool("queue.freed.inBackoff", n.queueInBackoff(queue, 1000));
        outBool("queue.freed.latched", n.queueMissingLatched(queue, 1000));
        n.queueLatchMissing(queue, 1000);
        n.queueMarkClosed(queue);
        outBool("queue.freed.isClosed", n.queueIsClosed(queue));
        outInt("queue.freed.close", n.queueClose(queue));
        outInt("queue.freed.pending", n.queuePendingLen(queue));
        n.queueFree(queue);
    }
}

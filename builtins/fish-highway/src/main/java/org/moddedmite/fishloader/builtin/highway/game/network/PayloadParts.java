package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.*;
import net.minecraft.network.protocol.PacketFlow;
import static org.moddedmite.fishloader.builtin.highway.game.network.PayloadWire.*;

/** One receiver per connection. Only the server can start a fragmented message. */
final class PayloadParts {
    static final int LIMIT = 1 << 20;
    static final long TIMEOUT = 15_000_000_000L;
    private static final int PART = 4, HEADER = 14, BODY = MAX - HEADER;
    private final Map<Integer, Pending> pending = new HashMap<>();
    private record Pending(ByteBuffer data, long start) {}
    private int reserved, lastId;
    private final boolean inMemory;
    private long window;
    private int frames, bytes;

    PayloadParts() { this(false); }

    PayloadParts(boolean inMemory) { this.inMemory = inMemory; }

    private void checkRate(int size, PacketFlow flow, long now) throws IOException {
        if (now - window >= 1_000_000_000L || frames == 0) {
            window = now;
            bytes = frames = 0;
        }
        bytes += size;
        int byteLimit = flow.isServerbound() ? LIMIT : 8 * LIMIT;
        if (++frames > 512 || bytes > byteLimit)
            throw new IOException("Payload receive rate exceeded: " + frames + "/512 frames, " + bytes + "/" + byteLimit + " bytes in 1s");
    }

    static byte[] slice(byte[] data, int id, int offset) {
        int size = Math.min(BODY, data.length - offset);
        return ByteBuffer.allocate(HEADER + size).put((byte) VERSION).put((byte) PART)
                .putInt(id).putInt(data.length).putInt(offset).put(data, offset, size).array();
    }

    static int advance(int offset) { return offset + BODY; }

    synchronized boolean expire(long now) {
        return pending.values().removeIf(part -> {
            if (now - part.start < TIMEOUT) return false;
            reserved -= part.data.capacity();
            return true;
        });
    }

    synchronized void clear() {
        pending.clear();
        reserved = 0;
    }

    synchronized byte[] accept(byte[] frame, PacketFlow flow, long now) throws IOException {
        if (frame == null || frame.length < 2 || frame.length > MAX || frame[0] != VERSION)
            throw new IOException("Invalid payload frame");
        // An integrated server can drain a whole tick's backlog in one local batch.
        if (!inMemory) checkRate(frame.length, flow, now);
        if (expire(now)) throw new IOException("Payload fragment timeout");
        if (frame[1] != PART) return frame;
        if (flow.isServerbound() || frame.length <= HEADER) throw new IOException("Invalid payload fragment");
        var buffer = ByteBuffer.wrap(frame).position(2);
        int id = buffer.getInt(), total = buffer.getInt(), offset = buffer.getInt();
        if (total <= MAX || total > LIMIT || offset < 0 || offset >= total ||
                buffer.remaining() != Math.min(BODY, total - offset)) throw new IOException("Invalid fragment bounds");
        if (offset == 0) {
            if (id <= lastId || pending.size() >= 4 || reserved + total > 2 * LIMIT)
                throw new IOException("Duplicate or excessive payload fragments");
            pending.put(id, new Pending(ByteBuffer.allocate(total), now));
            reserved += total;
            lastId = id;
        }
        var part = pending.get(id);
        if (part == null || part.data.capacity() != total || part.data.position() != offset)
            throw new IOException("Out of order payload fragment");
        part.data.put(buffer);
        if (part.data.hasRemaining()) return null;
        pending.remove(id);
        reserved -= total;
        return part.data.array();
    }
}

package org.moddedmite.fishloader.builtin.highway.game;

import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.resources.Identifier;

/** The registry handshake fixes the sorted advancement indices before play. Each connection owns its view. */
public final class AdvancementSync {
    public interface Connection { AdvancementSync highway$advancements(); }
    private static final String CHANNEL = "fish:advancements";
    private static final int BATCH = 4000;
    private final Map<Identifier,Integer> progress = new HashMap<>();
    private final Queue<Identifier> toasts = new ArrayDeque<>();
    private int visibilityRevision;

    static void send(Collection<Identifier> ids, ToIntFunction<Identifier> count, Set<Identifier> toasts,
                     Consumer<Packet250CustomPayload> send) {
        var it = ids.iterator();
        for (int remaining = ids.size(); remaining > 0; remaining -= BATCH) {
            var buffer = ByteBuffer.allocate(8 * Math.min(BATCH, remaining));
            while (buffer.hasRemaining()) {
                var id = it.next();
                // The count sign bit marks a live completion, including one before the first flush.
                int flags = toasts.contains(id) ? Integer.MIN_VALUE : 0;
                buffer.putInt(Collections.binarySearch(AdvancementPacks.order(), id)).putInt(count.applyAsInt(id) | flags);
            }
            send.accept(new Packet250CustomPayload(CHANNEL, buffer.array()));
        }
    }

    public synchronized boolean receive(Packet250CustomPayload packet) {
        if (!CHANNEL.equals(packet.channel)) return false;
        var bytes = packet.data;
        if (bytes == null || bytes.length == 0 || bytes.length > BATCH * 8 || bytes.length % 8 != 0)
            throw new IllegalArgumentException("Invalid advancement payload");
        var buffer = ByteBuffer.wrap(bytes);
        var order = AdvancementPacks.order();
        var batch = new HashMap<Identifier,Integer>();
        var pending = new ArrayList<Identifier>();
        boolean changed = false;
        while (buffer.hasRemaining()) {
            int index = buffer.getInt(), encoded = buffer.getInt();
            int count = encoded & Integer.MAX_VALUE;
            if (index < 0 || index >= order.size()) throw new IllegalArgumentException("Invalid advancement index");
            var id = order.get(index);
            var def = AdvancementPacks.definitions().get(id);
            int total = def.requirements().size();
            if (count > total || batch.put(id, count) != null
                    || (encoded < 0 && (count != total || !def.display().showToast())))
                throw new IllegalArgumentException("Invalid progress for " + id);
            boolean wasDone = count(id) == total;
            if (encoded < 0 && !wasDone) pending.add(id);
            if (def.display().hidden() && wasDone != (count == total)) changed = true;
        }
        progress.putAll(batch);
        toasts.addAll(pending);
        if (changed) visibilityRevision++;
        return true;
    }

    public synchronized int visibilityRevision() { return visibilityRevision; }
    public synchronized Identifier pollToast() { return toasts.poll(); }
    public synchronized boolean completed(Identifier id) {
        return count(id) == AdvancementPacks.definitions().get(id).requirements().size();
    }
    public synchronized int count(Identifier id) { return progress.getOrDefault(id, 0); }
}

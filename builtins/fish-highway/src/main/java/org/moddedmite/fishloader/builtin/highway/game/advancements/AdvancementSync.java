package org.moddedmite.fishloader.builtin.highway.game.advancements;

import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.resources.Identifier;

/** The registry handshake fixes the sorted advancement indices before play. Each connection owns its view. */
public final class AdvancementSync {
    public interface Connection { AdvancementSync highway$advancements(); }
    record Entry(int total, boolean showToast, boolean hidden) {}
    interface Catalog {
        Object token();
        List<Identifier> ids();
        Entry get(Identifier id);
    }

    private static final String CHANNEL = "fish:advancements";
    private static final int BATCH = 4000;
    private final Map<Identifier,Integer> progress = new HashMap<>();
    private final Queue<Identifier> toasts = new ArrayDeque<>();
    private final Supplier<Catalog> source;
    private int visibilityRevision;
    private Catalog catalog;

    public AdvancementSync() {
        this(AdvancementSync::currentCatalog);
    }

    AdvancementSync(Supplier<Catalog> source) {
        this.source = source;
        this.catalog = source.get();
    }

    private static Catalog currentCatalog() {
        var data = AdvancementData.current();
        return new Catalog() {
            @Override public Object token() { return data; }
            @Override public List<Identifier> ids() { return data.ids(); }
            @Override public Entry get(Identifier id) {
                var def = data.entries().get(id);
                if (def == null) return null;
                var display = def.display();
                return new Entry(def.requirements().size(),
                        display.map(net.minecraft.advancements.DisplayInfo::showToast).orElse(false),
                        display.map(net.minecraft.advancements.DisplayInfo::hidden).orElse(false));
            }
        };
    }

    private void refresh() {
        var next = source.get();
        if (catalog.token() == next.token()) return;
        catalog = next;
        progress.clear();
        toasts.clear();
        visibilityRevision++;
    }

    // Distinct from every valid batch (one or more 8-byte entries), even for an empty tree.
    public static void reset(Consumer<Packet250CustomPayload> send) {
        send.accept(new Packet250CustomPayload(CHANNEL, ByteBuffer.allocate(4).putInt(-1).array()));
    }

    public static void send(List<Identifier> order, Collection<Identifier> ids, ToIntFunction<Identifier> count, Set<Identifier> toasts,
                     Consumer<Packet250CustomPayload> send) {
        var it = ids.iterator();
        for (int remaining = ids.size(); remaining > 0; remaining -= BATCH) {
            var buffer = ByteBuffer.allocate(8 * Math.min(BATCH, remaining));
            while (buffer.hasRemaining()) {
                var id = it.next();
                // The count sign bit marks a live completion, including one before the first flush.
                int flags = toasts.contains(id) ? Integer.MIN_VALUE : 0;
                buffer.putInt(Collections.binarySearch(order, id)).putInt(count.applyAsInt(id) | flags);
            }
            send.accept(new Packet250CustomPayload(CHANNEL, buffer.array()));
        }
    }

    public synchronized boolean receive(Packet250CustomPayload packet) {
        if (!CHANNEL.equals(packet.channel)) return false;
        refresh();
        var bytes = packet.data;
        if (bytes != null && bytes.length == 4 && ByteBuffer.wrap(bytes).getInt() == -1) {
            progress.clear();
            toasts.clear();
            visibilityRevision++;
            return true;
        }
        if (bytes == null || bytes.length == 0 || bytes.length > BATCH * 8 || bytes.length % 8 != 0)
            throw new IllegalArgumentException("Invalid advancement payload");
        var buffer = ByteBuffer.wrap(bytes);
        var order = catalog.ids();
        var batch = new HashMap<Identifier,Integer>();
        var pending = new ArrayList<Identifier>();
        boolean changed = false;
        while (buffer.hasRemaining()) {
            int index = buffer.getInt(), encoded = buffer.getInt();
            int count = encoded & Integer.MAX_VALUE;
            if (index < 0 || index >= order.size()) throw new IllegalArgumentException("Invalid advancement index");
            var id = order.get(index);
            var def = catalog.get(id);
            int total = def.total();
            if (count > total || batch.put(id, count) != null
                    || (encoded < 0 && (count != total || !def.showToast())))
                throw new IllegalArgumentException("Invalid progress for " + id);
            boolean wasDone = progress.getOrDefault(id, 0) == total;
            if (encoded < 0 && !wasDone) pending.add(id);
            if (def.hidden() && wasDone != (count == total)) changed = true;
        }
        progress.putAll(batch);
        toasts.addAll(pending);
        if (changed) visibilityRevision++;
        return true;
    }

    public synchronized int visibilityRevision() { refresh(); return visibilityRevision; }
    public synchronized Identifier pollToast() { refresh(); return toasts.poll(); }
    public synchronized boolean completed(Identifier id) {
        refresh();
        var definition = catalog.get(id);
        return definition != null && progress.getOrDefault(id, 0) == definition.total();
    }
    public synchronized boolean suppressesHint(Identifier id) {
        refresh();
        var definition = catalog.get(id);
        if (definition == null) return false;
        var count = progress.get(id);
        return count == null || count == definition.total();
    }
    public synchronized int count(Identifier id) { refresh(); return progress.getOrDefault(id, 0); }
}

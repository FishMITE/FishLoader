package net.neoforged.neoforge.common.world.chunk;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class ForcedChunkManager {
    private static final int MAX_TICKETS_PER_CONTROLLER = 256;
    private static final int MAX_RESIDENT_CHUNKS = 1024;

    private ForcedChunkManager() {}
    private static Map<Identifier, TicketController> controllers = Map.of();
    private static final Map<WorldServer, State> worlds = new IdentityHashMap<>();
    public static void init() {
        Map<Identifier, TicketController> registry = new LinkedHashMap<>();
        ModEvents.broadcast(() -> new RegisterTicketControllersEvent(registry));
        controllers = Map.copyOf(registry);
    }

    record Key(Identifier id, Object owner, long pos, boolean spawn) {}
    public record Request(Identifier controller, Object owner, long chunk, boolean naturalSpawning, long expiresAt) {}
    public interface Lease extends AutoCloseable { @Override void close(); }
    public interface Watchers { boolean fish$watching(int x, int z); }

    public static final class Data extends WorldSavedData {
        private NBTTagCompound saved;
        public Data(String name) { super(name); }
        public void readFromNBT(NBTTagCompound tag) { saved = tag; }
        public void writeToNBT(NBTTagCompound tag) {
            if (saved != null) tag.setTag("tickets", saved.getTag("tickets").copy());
        }
    }

    private static final class State {
        final Thread thread = Thread.currentThread();
        final Map<Key, Long> tickets = new LinkedHashMap<>();
        final Map<Long,Integer> refs = new HashMap<>(), targets = new HashMap<>(), spawning = new HashMap<>();
        final Data data;
        long tick;
        boolean busy;
        final String dimension;
        State(Data data, WorldServer level) {
            this.data = data;
            dimension = level.provider.getDimensionName();
        }

        void save() {
            var root = new NBTTagCompound();
            root.setInteger("version", 1);
            root.setString("dimension", dimension);
            var entries = new NBTTagList();
            for (Key key : tickets.keySet()) {
                if (key.owner instanceof Lease) continue;
                var tag = new NBTTagCompound();
                tag.setString("controller", key.id.toString());
                tag.setLong("pos", key.pos);
                tag.setBoolean("spawn", key.spawn);
                if (key.owner instanceof BlockPos b) tag.setLong("block", b.asLong());
                else tag.setString("uuid", key.owner.toString());
                entries.appendTag(tag);
            }
            root.setTag("entries", entries);
            data.saved = new NBTTagCompound();
            data.saved.setTag("tickets", root);
            data.markDirty();
        }

        void restore(WorldServer level) {
            if (data.saved == null) return;
            var root = data.saved.getCompoundTag("tickets");
            if (root.getInteger("version") != 1 || !dimension.equals(root.getString("dimension")) || !root.hasKey("entries"))
                throw new IllegalStateException("Unsupported chunk ticket storage");
            var entries = root.getTagList("entries");
            Map<Identifier,Set<Key>> pending = new LinkedHashMap<>();
            for (int i = 0; i < entries.tagCount(); i++) {
                var tag = (NBTTagCompound) entries.tagAt(i);
                var id = Identifier.parse(tag.getString("controller"));
                if (!tag.hasKey("pos") || !tag.hasKey("spawn") || tag.hasKey("block") == tag.hasKey("uuid"))
                    throw new IllegalStateException("Invalid ticket for " + id);
                Object owner = tag.hasKey("block") ? BlockPos.of(tag.getLong("block")) : UUID.fromString(tag.getString("uuid"));
                pending.computeIfAbsent(id, ignored -> new LinkedHashSet<>()).add(new Key(id, owner, tag.getLong("pos"), tag.getBoolean("spawn")));
            }
            for (var entry : pending.entrySet()) {
                var controller = controllers.get(entry.getKey());
                if (controller == null) {
                    System.err.println("Discarding tickets for missing controller " + entry.getKey());
                    entry.getValue().clear();
                } else if (controller.callback() != null)
                    controller.callback().validateTickets(level, new TicketHelper(entry.getValue()));
            }
            for (var group : pending.values()) for (Key key : group) add(level, key, 0);
            if (tickets.size() != entries.tagCount()) save();
        }

        void add(WorldServer level, Key key, long expiry) {
            if (tickets.keySet().stream().filter(k -> k.id.equals(key.id)).count() >= MAX_TICKETS_PER_CONTROLLER)
                throw new IllegalStateException("Ticket limit for " + key.id);
            int x = (int)key.pos, z = (int)(key.pos >> 32);
            if (Math.abs((long)x) > 1874997 || Math.abs((long)z) > 1874997)
                throw new IllegalArgumentException("Chunk outside world");
            List<Long> fresh = new ArrayList<>();
            for (long pos : area(key.pos)) if (!refs.containsKey(pos)) fresh.add(pos);
            int required = refs.size() + fresh.size();
            if (required > MAX_RESIDENT_CHUNKS)
                throw new IllegalStateException("Ticket needs " + required + " resident chunks for " + key.id);
            var provider = level.theChunkProviderServer;
            try {
                for (long pos : fresh) {
                    int cx = (int)pos, cz = (int)(pos >> 32);
                    var chunk = provider.loadChunk(cx, cz);
                    if (chunk == null || chunk == provider.defaultEmptyChunk || chunk.xPosition != cx || chunk.zPosition != cz)
                        throw new IllegalStateException("Failed loading chunk " + cx + "," + cz);
                }
            } catch (RuntimeException | Error failure) {
                for (long pos : fresh) release(level, pos);
                throw failure;
            }
            for (long pos : area(key.pos)) refs.merge(pos, 1, Integer::sum);
            tickets.put(key, expiry);
            targets.merge(key.pos, 1, Integer::sum);
            if (key.spawn) spawning.merge(key.pos, 1, Integer::sum);
        }

        void remove(WorldServer level, Key key) {
            tickets.remove(key);
            decrement(targets, key.pos);
            if (key.spawn) decrement(spawning, key.pos);
            for (long pos : area(key.pos)) if (decrement(refs, pos)) release(level, pos);
        }
    }

    private static long[] area(long pos) {
        long[] result = new long[25];
        int i = 0;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
            result[i++] = ChunkCoordIntPair.chunkXZ2Int((int)pos + x, (int)(pos >> 32) + z);
        return result;
    }
    private static boolean decrement(Map<Long,Integer> counts, long pos) {
        return counts.compute(pos, (k,v) -> v == 1 ? null : v - 1) == null;
    }
    private static void release(WorldServer level, long pos) {
        int x = (int)pos, z = (int)(pos >> 32);
        if (level.theChunkProviderServer.chunkExists(x,z) && !((Watchers)(Object)level.getPlayerManager()).fish$watching(x,z))
            level.theChunkProviderServer.unloadChunksIfNotNearSpawn(x,z);
    }
    public static void bind(WorldServer level) {
        if (worlds.containsKey(level)) return;
        String name = "fish_tickets_" + level.provider.dimensionId;
        var data = (Data)level.loadItemData(Data.class, name);
        if (data == null) {
            data = new Data(name);
            level.setItemData(name, data);
        }
        State state = new State(data, level);
        worlds.put(level, state);
        state.busy = true;
        try { state.restore(level); }
        catch (RuntimeException | Error failure) { worlds.remove(level); throw failure; }
        finally { state.busy = false; }
    }
    public static void unload(WorldServer level) {
        worlds.remove(level);
        net.neoforged.neoforge.common.util.FakePlayerFactory.unloadLevel(level);
    }
    public static void checkThread(WorldServer level) {
        var s = worlds.get(level);
        if (s == null || s.thread != Thread.currentThread()) throw new IllegalStateException("Inactive world or wrong server thread");
    }
    private static State checked(WorldServer level, TicketController controller) {
        checkThread(level);
        if (!controllers.containsKey(controller.id())) throw new IllegalArgumentException("Unregistered " + controller.id());
        State s = worlds.get(level);
        if (s.busy) throw new IllegalStateException("Recursive chunk ticket change");
        return s;
    }
    static boolean change(WorldServer level, TicketController controller, Object owner, int x, int z, boolean add, boolean spawn) {
        State s = checked(level, controller);
        Key key = new Key(controller.id(), Objects.requireNonNull(owner), ChunkCoordIntPair.chunkXZ2Int(x,z), spawn);
        if (s.tickets.containsKey(key) == add) return false;
        s.busy = true;
        try {
            if (add) s.add(level, key, 0);
            else s.remove(level, key);
            s.save();
            return true;
        } finally { s.busy = false; }
    }
    static Lease acquire(WorldServer level, TicketController controller, int x, int z, long ticks, boolean spawn) {
        State s = checked(level, controller);
        if (ticks < 0) throw new IllegalArgumentException("Negative duration");
        class Handle implements Lease {
            final Key key = new Key(controller.id(), this, ChunkCoordIntPair.chunkXZ2Int(x,z), spawn);
            public void close() {
                if (worlds.get(level) != s) return;
                checked(level, controller);
                if (s.tickets.containsKey(key)) s.remove(level, key);
            }
        }
        Handle handle = new Handle();
        s.busy = true;
        try { s.add(level, handle.key, ticks == 0 ? 0 : Math.addExact(s.tick, ticks)); }
        finally { s.busy = false; }
        return handle;
    }
    public static void tick(WorldServer level) {
        State s = worlds.get(level);
        if (s == null || s.tickets.isEmpty()) return;
        s.tick++;
        var expired = s.tickets.entrySet().stream().filter(e -> e.getValue() > 0 && e.getValue() <= s.tick).map(Map.Entry::getKey).toList();
        for (Key k : expired) s.remove(level, k);
    }
    public static List<Request> requests(WorldServer level) {
        checkThread(level);
        return worlds.get(level).tickets.entrySet().stream().map(e -> {
            Key k = e.getKey();
            return new Request(k.id, k.owner instanceof Lease ? null : k.owner, k.pos, k.spawn, e.getValue());
        }).toList();
    }
    public static List<Request> requests(WorldServer level, Identifier controller, Object owner) {
        return requests(level).stream().filter(r -> r.controller.equals(controller) && Objects.equals(r.owner, owner)).toList();
    }
    public static int residentCount(WorldServer level) {
        State s = worlds.get(level);
        return s == null ? 0 : s.refs.size();
    }
    public static boolean hasForcedChunks(WorldServer level) { return residentCount(level) > 0; }
    public static boolean resident(WorldServer level, long pos) {
        State s = worlds.get(level);
        return s != null && s.refs.containsKey(pos);
    }
    public static Set<Long> targets(WorldServer level, boolean spawningOnly) {
        State s = worlds.get(level);
        return s == null ? Set.of() : Set.copyOf((spawningOnly ? s.spawning : s.targets).keySet());
    }
}

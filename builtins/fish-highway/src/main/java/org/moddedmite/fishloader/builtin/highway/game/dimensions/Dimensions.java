package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import org.moddedmite.fishloader.builtin.highway.game.serialization.ExtendedChunkLoader;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import java.io.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.PreparedTerrain;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions.DirectoryAccess;

/** Register during mod initialization. Factories are invoked separately for each world. */
public final class Dimensions {
    private Dimensions() {}
    @FunctionalInterface
    public interface Source {
        Map<Identifier,ChunkGeneratorFactory> load(Path save) throws IOException;
    }

    private static final List<Source> sources = new ArrayList<>();
    private static final Set<Integer> reserved = new HashSet<>();
    private static volatile Layout active;
    private static Pending pending;
    private static TerrainPrefetch prefetch;

    public static Optional<TerrainPrefetch> prefetch() { return Optional.ofNullable(prefetch); }

    public static void tick(MinecraftServer server) {
        if (prefetch!=null && active!=null && active.server()==server) prefetch.tick();
    }

    public static Optional<PreparedTerrain> claimTerrain(World world,int x,int z) {
        return prefetch==null ? Optional.empty() : prefetch.claim(world,x,z);
    }

    public static void discardTerrain(World world,int x,int z) {
        if (prefetch!=null) prefetch.discard(world,x,z);
    }
    private record Pending(Layout layout, DimensionManifest.Plan<Identifier> plan, WorldServer[] worlds, long[][] times) {}

    public static synchronized void register(Source source) {
        if (active != null || pending != null) throw new IllegalStateException("Late dimension registration");
        sources.add(Objects.requireNonNull(source));
    }

    public static synchronized void reserve(int id) {
        if (active != null || pending != null || !reserved.add(id)) throw new IllegalStateException("Duplicate or late ID "+id);
    }

    public record Layout(MinecraftServer server, Thread owner, ISaveHandler storage, Path directory, List<Integer> ids,
                         Map<Integer,Identifier> keys, Map<Identifier,ChunkGeneratorFactory> factories) {}

    public static synchronized void open(MinecraftServer server, ISaveHandler storage) throws IOException {
        if (active != null || pending != null) throw new IllegalStateException("Another save is active");
        Path directory = ((DirectoryAccess)storage).dimensions$directory().toPath();
        if (sources.isEmpty() && Files.notExists(directory.resolve("fish-dimensions.tsv"))) return;
        if (!(storage instanceof AnvilSaveHandler) || server.worldServers.length != 4)
            throw new IOException("Unsupported storage or dimension layout");
        storage.checkSessionLock();
        Map<Identifier,ChunkGeneratorFactory> factories = new LinkedHashMap<>();
        var opened = new ArrayList<ChunkGeneratorFactory>();
        try {
            var layouts = new HashMap<Identifier,DimensionManifest.Layout>();
            for (Source source : sources) {
                var loaded = Map.copyOf(source.load(directory));
                opened.addAll(loaded.values());
                for (var entry : loaded.entrySet()) {
                    var key = entry.getKey();
                    if (key.equals(PlayerTravel.OVERWORLD)) throw new IOException("Reserved dimension "+key);
                    if (factories.putIfAbsent(key,entry.getValue()) != null) throw new IOException("Duplicate dimension "+key);
                    layouts.put(key,entry.getValue().layout());
                }
            }
            var plan = DimensionManifest.plan(directory,layouts,reserved,Identifier::parse);
            Map<Integer,Identifier> keys = new TreeMap<>();
            plan.ids().forEach((key,id) -> keys.put(id,key));
            var ids = List.copyOf(keys.keySet());
            var layout = new Layout(server,Thread.currentThread(),storage,directory,ids,Map.copyOf(keys),Map.copyOf(factories));
            pending = new Pending(layout,plan,server.worldServers,server.timeOfLastDimensionTick);
            server.worldServers = new WorldServer[4+ids.size()];
            server.timeOfLastDimensionTick = new long[server.worldServers.length][100];
        } catch (IOException | RuntimeException | Error failure) {
            release(opened,failure);
            throw failure;
        }
    }

    private static void release(Collection<ChunkGeneratorFactory> factories, Throwable failure) {
        var seen = Collections.newSetFromMap(new IdentityHashMap<ChunkGeneratorFactory,Boolean>());
        RuntimeException first = null;
        for (var factory : factories) if (seen.add(factory)) {
            try { factory.close(); }
            catch (RuntimeException e) {
                if (failure != null) failure.addSuppressed(e);
                else if (first == null) first = e;
                else first.addSuppressed(e);
            }
        }
        if (first != null) throw first;
    }

    /** Both host loops store slot zero before calling addWorldAccess for the first time. */
    public static synchronized void bind(MinecraftServer server) throws IOException {
        var candidate = pending;
        if (candidate == null || candidate.layout.server != server) return;
        var layout = candidate.layout;
        if (layout.owner != Thread.currentThread()) throw new IllegalStateException("Foreign bootstrap thread");
        try {
            long seed = Objects.requireNonNull(server.worldServers[0],"Missing overworld").getSeed();
            for (var id : layout.ids) layout.factories.get(layout.keys.get(id)).bind(seed);
            if (Boolean.getBoolean("fish.highway.terrainPrefetch")) prefetch = new TerrainPrefetch(layout);
            layout.storage.checkSessionLock();
            candidate.plan.commit();
            pending = null;
            active = layout;
        } catch (IOException | RuntimeException | Error failure) {
            pending = null;
            server.worldServers = candidate.worlds;
            server.timeOfLastDimensionTick = candidate.times;
            if (prefetch!=null) {
                prefetch.close();
                prefetch = null;
            }
            release(layout.factories.values(),failure);
            throw failure;
        }
    }

    public static synchronized Layout starting(MinecraftServer server) {
        return pending != null && pending.layout.server == server ? pending.layout : active;
    }

    public static synchronized void close(MinecraftServer server) {
        var layout = starting(server);
        if (layout == null || layout.server != server) return;
        pending = null;
        active = null;
        var previous = prefetch;
        prefetch = null;
        try {
            if (previous!=null) previous.close();
        } finally {
            release(layout.factories.values(),null);
        }
    }

    public static Chunk getChunkNow(World world,int x,int z) {
        if (world.isRemote && world.provider instanceof Provider) {
            var chunk = world.getChunkProvider().getChunkIfItExists(x,z);
            return chunk==null || chunk.isEmpty() ? null : chunk;
        }
        var session = active;
        if (session == null || session.owner()!=Thread.currentThread()
                || !(world.provider instanceof Provider provider) || provider.layout==null
                || session.server().worldServerForDimension(provider.dimensionId)!=world) return null;
        return world.getChunkProvider().getChunkIfItExists(x,z);
    }

    public static Optional<Identifier> getBiome(World world,int x,int y,int z) {
        var data = org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.of(getChunkNow(world,x>>4,z>>4));
        return data == null || !data.heights.contains(y) ? Optional.empty() : Optional.of(data.manager.getBiome(x,y,z));
    }

    public static Layout layout() { return active; }

    public static WorldProvider provider(int id) {
        var layout = active;
        if (layout == null || !layout.keys.containsKey(id)) return null;
        var key = layout.keys.get(id);
        return new Provider(id,key,layout.factories.get(key),null,DimensionEnvironment.DEFAULT,layout.factories.get(key).layout());
    }

    public interface SkyAccess { void highway$setSkyLight(boolean enabled); }

    public static final class Provider extends WorldProvider {
        private final ChunkGeneratorFactory factory;
        public final DimensionManifest.Layout layout;
        private final BiomeGenBase fallback;
        public final Identifier key;
        private ExtendedChunkLoader storage;

        public ExtendedChunkLoader storage() {
            return Objects.requireNonNull(storage,"Dimension storage not attached");
        }

        public IChunkLoader attachStorage(java.nio.file.Path directory) {
            if (storage != null) throw new IllegalStateException("Storage already attached");
            return storage = new ExtendedChunkLoader(directory,this);
        }

        private DimensionEnvironment environment;
        public boolean acceptsBiome(Identifier id) { return factory != null && factory.acceptsBiome(id); }
        public DimensionEnvironment environment() { return environment; }

        Provider(int id, Identifier key, ChunkGeneratorFactory factory, BiomeGenBase fallback, DimensionEnvironment environment, DimensionManifest.Layout layout) {
            super(id,key.toString());
            this.factory = factory;
            this.layout = Objects.requireNonNull(layout);
            ((SkyAccess)(Object)this).highway$setSkyLight(layout.hasSkyLight());
            this.key = key;
            this.fallback = fallback;
            this.environment = environment;
        }
        @Override protected void registerWorldChunkManager() {
            worldChunkMgr = factory == null
                    ? new WorldChunkManagerHell(fallback,fallback.temperature,fallback.rainfall)
                    : Objects.requireNonNull(factory.biomes(worldObj));
        }
        @Override protected void generateLightBrightnessTable() {
            if (factory != null) environment = factory.environment();
            super.generateLightBrightnessTable();
            float ambient = environment.ambient();
            for (int i=0;i<lightBrightnessTable.length;i++)
                lightBrightnessTable[i] += (1-lightBrightnessTable[i])*ambient;
        }
        @Override public float calculateCelestialAngle(long time, float partial) {
            return environment.sunAngle()<0 ? super.calculateCelestialAngle(time,partial) : environment.sunAngle()/360;
        }
        public Vec3 color(int rgb) {
            return worldObj.getWorldVec3Pool().getVecFromPool((rgb>>16)/255.0,((rgb>>8)&255)/255.0,(rgb&255)/255.0);
        }
        @Override public Vec3 getFogColor(float angle, float partial, EntityLivingBase viewer) {
            int fog = environment.fogColor();
            return fog<0 ? super.getFogColor(angle,partial,viewer) : color(fog);
        }
        @Override public IChunkProvider createChunkGenerator() {
            if (factory == null) throw new IllegalStateException("Client cannot generate "+key);
            return Objects.requireNonNull(factory.chunks(worldObj));
        }
        @Override public boolean canRespawnHere() { return false; }
    }
}

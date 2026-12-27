package org.moddedmite.fishloader.builtin.dimensions.game;

import org.moddedmite.fishloader.builtin.worldgen.api.DimensionEnvironment;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.worldgen.api.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions.DirectoryAccess;

/** Register during mod initialization. Factories are invoked separately for each world. */
public final class Dimensions {
    private Dimensions() {}
    public interface Factory {
        default DimensionEnvironment environment() { return DimensionEnvironment.DEFAULT; }
        default double coordinateScale() { return 1.0; }
        default Collection<BiomeGenBase> clientBiomes() { return List.of(BiomeGenBase.plains); }
        WorldChunkManager biomes(World world);
        IChunkProvider chunks(World world);
    }
    @FunctionalInterface
    public interface Source {
        Map<Identifier,Factory> load(Path save) throws IOException;
    }

    private static final List<Source> sources = new ArrayList<>();
    private static final Set<Integer> reserved = new HashSet<>();
    private static volatile Layout active;

    public static synchronized void register(Source source) {
        if (active != null) throw new IllegalStateException("Late dimension registration");
        sources.add(Objects.requireNonNull(source));
    }

    public static synchronized void reserve(int id) {
        if (active != null || !reserved.add(id)) throw new IllegalStateException("Duplicate or late ID "+id);
    }

    public record Layout(MinecraftServer server, Thread owner, ISaveHandler storage, Path directory, List<Integer> ids,
                         Map<Integer,Identifier> keys, Map<Identifier,Factory> factories) {}

    public static synchronized void open(MinecraftServer server, ISaveHandler storage) throws IOException {
        if (active != null) throw new IllegalStateException("Another save is active");
        Path directory = ((DirectoryAccess)storage).dimensions$directory().toPath();
        if (sources.isEmpty() && Files.notExists(directory.resolve("fish-dimensions.tsv"))) return;
        if (!(storage instanceof AnvilSaveHandler) || server.worldServers.length != 4)
            throw new IOException("Unsupported storage or dimension layout");
        storage.checkSessionLock();
        Map<Identifier,Factory> factories = new LinkedHashMap<>();
        for (Source source : sources) {
            for (var entry : Map.copyOf(source.load(directory)).entrySet()) {
                if (entry.getKey().equals(PlayerTravel.OVERWORLD)) throw new IOException("Reserved dimension "+entry.getKey());
                if (factories.putIfAbsent(entry.getKey(),entry.getValue()) != null)
                    throw new IOException("Duplicate dimension "+entry.getKey());
            }
        }
        var mapping = DimensionManifest.allocate(directory,factories.keySet(),reserved,Identifier::parse);
        Map<Integer,Identifier> keys = new TreeMap<>();
        mapping.forEach((key,id) -> keys.put(id,key));
        var ids = List.copyOf(keys.keySet());
        server.worldServers = new WorldServer[4+ids.size()];
        server.timeOfLastDimensionTick = new long[server.worldServers.length][100];
        active = new Layout(server,Thread.currentThread(),storage,directory,ids,Map.copyOf(keys),Map.copyOf(factories));
    }

    public static synchronized void close(MinecraftServer server) {
        if (active != null && active.server == server) active = null;
    }

    public static Layout layout() { return active; }

    public static WorldProvider provider(int id) {
        var layout = active;
        if (layout == null || !layout.keys.containsKey(id)) return null;
        var key = layout.keys.get(id);
        return new Provider(id,key,layout.factories.get(key),null,DimensionEnvironment.DEFAULT);
    }

    public static final class Provider extends WorldProvider {
        private final Factory factory;
        private final BiomeGenBase fallback;
        public final Identifier key;

        private DimensionEnvironment environment;
        public DimensionEnvironment environment() { return environment; }

        Provider(int id, Identifier key, Factory factory, BiomeGenBase fallback, DimensionEnvironment environment) {
            super(id,key.toString());
            this.factory = factory;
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

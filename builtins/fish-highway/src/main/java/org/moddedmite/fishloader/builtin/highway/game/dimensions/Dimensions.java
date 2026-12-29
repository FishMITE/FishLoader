package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import org.moddedmite.fishloader.builtin.highway.game.serialization.ExtendedChunkLoader;
import org.moddedmite.fishloader.builtin.highway.game.serialization.DimensionIO;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistryPreservation;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import java.io.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.FlatLevelSource;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.PreparedTerrain;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.UpgradePolicy;
import org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions.DirectoryAccess;

/** Register during mod initialization. Factories are invoked separately for each world. */
public final class Dimensions {
    private Dimensions() {}
    @FunctionalInterface
    public interface Source {
        Map<Identifier,ChunkGeneratorFactory> load(Path save) throws IOException;
    }

    @FunctionalInterface
    public interface DefinitionSource {
        DimensionDefinition create(Path save) throws IOException;
    }

    private static final Map<Identifier,DefinitionSource> definitions = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends net.minecraft.world.level.levelgen.densityfunction.DensitySampler>> densityFunctions = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary.Definition>> biomeSources = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends net.minecraft.world.level.levelgen.material.condition.MaterialCondition>> materialConditions = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends WorldgenTypes.Carver>> carvers = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends net.minecraft.world.level.levelgen.feature.FeatureTypes.Definition<BlockState>>> features = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends net.minecraft.world.level.levelgen.placement.PlacementModifierTypes.Definition<BlockState>>> placementModifiers = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes.Definition<BlockState>>> structureProcessors = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends WorldgenTypes.Placement>> structurePlacements = new LinkedHashMap<>();
    private static final Map<Identifier,MapCodec<? extends WorldgenTypes.Generator<BlockState>>> generators = new LinkedHashMap<>();
    private static volatile boolean registriesBound;
    private static final Set<Identifier> BUILTINS = Set.of(Identifier.parse("minecraft:noise"),
            FlatLevelSource.TYPE);
    private static final List<Source> sources = new ArrayList<>();
    private static final Map<Identifier,UpgradePolicy> policies = new HashMap<>();
    private static final Set<Integer> reserved = new HashSet<>();
    private static volatile Layout active;
    private static Pending pending;
    private static TerrainPrefetch prefetch;

    public static Optional<TerrainPrefetch> prefetch() { return Optional.ofNullable(prefetch); }

    public static void tick(MinecraftServer server) {
        if (active==null || active.server()!=server) return;
        active.io.tick();
        if (prefetch!=null) prefetch.tick();
        PlayerTravel.tick();
    }

    public static Optional<PreparedTerrain> claimTerrain(World world,int x,int z) {
        return prefetch==null ? Optional.empty() : prefetch.claim(world,x,z);
    }

    public static void discardTerrain(World world,int x,int z) {
        if (prefetch!=null) prefetch.discard(world,x,z);
    }
    private record Pending(Layout layout, DimensionManifest.Plan<Identifier> plan, DimensionSnapshots snapshots, WorldServer[] worlds, long[][] times) {}

    public static synchronized void register(Source source) {
        if (active != null || pending != null) throw new IllegalStateException("Late dimension registration");
        sources.add(Objects.requireNonNull(source));
    }

    /** Set during initialization. Server operators may override the choice per dimension at startup. */
    public static synchronized void upgradePolicy(Identifier key, UpgradePolicy policy) {
        if (active!=null || pending!=null || policies.putIfAbsent(Objects.requireNonNull(key),Objects.requireNonNull(policy))!=null)
            throw new IllegalStateException("Duplicate or late upgrade policy for "+key);
    }

    private static UpgradePolicy policy(Identifier key) {
        var fallback = policies.getOrDefault(key,UpgradePolicy.KEEP_EXISTING);
        var selected = UpgradePolicy.valueOf(System.getProperty("fish.dimensions.upgrade."+key,fallback.name()));
        if (selected==UpgradePolicy.MIGRATE)
            throw new IllegalArgumentException("Use DimensionMigration.copy on a closed save for "+key);
        return selected;
    }

    /** With KEEP_EXISTING the source is called only when first adding the dimension to a save. */
    public static synchronized void registerDefinition(Identifier key, DefinitionSource source) {
        if (active!=null || pending!=null || Objects.requireNonNull(key).equals(PlayerTravel.OVERWORLD)
                || definitions.putIfAbsent(key,Objects.requireNonNull(source))!=null)
            throw new IllegalStateException("Reserved, duplicate or late dimension "+key);
    }

    private static void checkWorldgenWritable(Identifier key) {
        if (active != null || pending != null || registriesBound)
            throw new IllegalStateException("Late worldgen codec registration for " + key);
    }

    public static synchronized void registerDensityFunction(Identifier key,
            MapCodec<? extends net.minecraft.world.level.levelgen.densityfunction.DensitySampler> codec) {
        checkWorldgenWritable(key);
        if (densityFunctions.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate density function " + key);
    }

    public static synchronized void registerBiomeSource(Identifier key,
            MapCodec<? extends org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary.Definition> codec) {
        checkWorldgenWritable(key);
        if (biomeSources.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate biome source " + key);
    }

    public static synchronized void registerMaterialCondition(Identifier key,
            MapCodec<? extends net.minecraft.world.level.levelgen.material.condition.MaterialCondition> codec) {
        checkWorldgenWritable(key);
        if (materialConditions.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate material condition " + key);
    }

    public static synchronized void registerCarver(Identifier key,
            MapCodec<? extends WorldgenTypes.Carver> codec) {
        checkWorldgenWritable(key);
        if (carvers.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate carver " + key);
    }

    public static synchronized void registerFeature(Identifier key,
            MapCodec<? extends net.minecraft.world.level.levelgen.feature.FeatureTypes.Definition<BlockState>> codec) {
        checkWorldgenWritable(key);
        if (features.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate feature " + key);
    }

    public static synchronized void registerPlacementModifier(Identifier key,
            MapCodec<? extends net.minecraft.world.level.levelgen.placement.PlacementModifierTypes.Definition<BlockState>> codec) {
        checkWorldgenWritable(key);
        if (placementModifiers.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate placement modifier " + key);
    }

    public static synchronized void registerStructureProcessor(Identifier key,
            MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes.Definition<BlockState>> codec) {
        checkWorldgenWritable(key);
        if (structureProcessors.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate structure processor " + key);
    }

    public static synchronized void registerStructurePlacement(Identifier key,
            MapCodec<? extends WorldgenTypes.Placement> codec) {
        checkWorldgenWritable(key);
        if (structurePlacements.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Duplicate structure placement " + key);
    }

    public static synchronized void registerGenerator(Identifier key,
            MapCodec<? extends WorldgenTypes.Generator<BlockState>> codec) {
        checkWorldgenWritable(key);
        if (BUILTINS.contains(key) || generators.putIfAbsent(Objects.requireNonNull(key), Objects.requireNonNull(codec)) != null)
            throw new IllegalStateException("Reserved, duplicate or late generator " + key);
    }

    /** Called by RegistryBootstrap before preflight/RegisterEvent so duplicates across APIs fail fast. */
    public static synchronized void flushWorldgenToRegistries() {
        flush(net.minecraft.core.registries.BuiltInRegistries.DENSITY_FUNCTION_TYPE, densityFunctions);
        flush(net.minecraft.core.registries.BuiltInRegistries.BIOME_SOURCE, biomeSources);
        flush(net.minecraft.core.registries.BuiltInRegistries.MATERIAL_CONDITION_TYPE, materialConditions);
        flush(net.minecraft.core.registries.BuiltInRegistries.CARVER_TYPE, carvers);
        flush(net.minecraft.core.registries.BuiltInRegistries.FEATURE_TYPE, features);
        flush(net.minecraft.core.registries.BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, placementModifiers);
        flush(net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_PROCESSOR, structureProcessors);
        flush(net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_PLACEMENT, structurePlacements);
        flush(net.minecraft.core.registries.BuiltInRegistries.CHUNK_GENERATOR, generators);
    }

    private static <T> void flush(net.minecraft.core.Registry<T> registry, Map<Identifier, T> entries) {
        entries.forEach((id, value) -> net.minecraft.core.Registry.register(registry, id, value));
    }

    /** Called by RegistryBootstrap after BuiltInRegistries are frozen. */
    public static synchronized void bindWorldgenRegistries() {
        capture(net.minecraft.core.registries.BuiltInRegistries.DENSITY_FUNCTION_TYPE, densityFunctions);
        capture(net.minecraft.core.registries.BuiltInRegistries.BIOME_SOURCE, biomeSources);
        capture(net.minecraft.core.registries.BuiltInRegistries.MATERIAL_CONDITION_TYPE, materialConditions);
        capture(net.minecraft.core.registries.BuiltInRegistries.CARVER_TYPE, carvers);
        capture(net.minecraft.core.registries.BuiltInRegistries.FEATURE_TYPE, features);
        capture(net.minecraft.core.registries.BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, placementModifiers);
        capture(net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_PROCESSOR, structureProcessors);
        capture(net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_PLACEMENT, structurePlacements);
        capture(net.minecraft.core.registries.BuiltInRegistries.CHUNK_GENERATOR, generators);
        registriesBound = true;
    }

    private static <T> void capture(net.minecraft.core.Registry<T> registry, Map<Identifier, T> target) {
        for (Identifier id : registry.keySet()) {
            target.putIfAbsent(id, registry.getValueOrThrow(id));
        }
    }

    static synchronized WorldgenTypes<BlockState> worldgenTypes() {
        var types = new WorldgenTypes<BlockState>();
        densityFunctions.forEach(types.densities::register);
        biomeSources.forEach(types.biomes::register);
        materialConditions.forEach(types.conditions::register);
        carvers.forEach(types.carvers::register);
        features.forEach(types.features::register);
        placementModifiers.forEach(types.modifiers::register);
        structureProcessors.forEach(types.processors::register);
        structurePlacements.forEach(types.placements::register);
        generators.forEach(types.generators::register);
        return types;
    }

    static synchronized WorldgenTypes<BlockState> generatorTypes() {
        return worldgenTypes();
    }

    static synchronized DimensionManifest.Catalog<Identifier> offlineCatalog(Path directory) throws IOException {
        for (var layout : new Layout[]{active,pending==null ? null : pending.layout})
            if (layout!=null && Files.isSameFile(directory,layout.directory)) throw new IOException("Close the world before migration");
        return DimensionManifest.load(directory,reserved,Identifier::parse);
    }

    public static synchronized void reserve(int id) {
        if (active != null || pending != null || !reserved.add(id)) throw new IllegalStateException("Duplicate or late ID "+id);
    }

    public enum Status { ACTIVE, OFFLINE }

    public record Layout(MinecraftServer server, Thread owner, ISaveHandler storage, Path directory, List<Integer> ids,
                         Map<Integer,Identifier> keys, Map<Identifier,ChunkGeneratorFactory> factories,
                         Map<Identifier,DimensionManifest.Entry> entries, DimensionIO io) {
        public Status status(Identifier key) {
            if (!entries.containsKey(key)) throw new IllegalArgumentException("Unknown dimension "+key);
            return factories.containsKey(key) ? Status.ACTIVE : Status.OFFLINE;
        }

        public Optional<Identifier> offline(int id) {
            if (keys.containsKey(id)) return Optional.empty();
            return entries.entrySet().stream().filter(e -> e.getValue().id()==id).map(Map.Entry::getKey).findFirst();
        }

        public Path directory(Identifier key) throws IOException {
            return entries.get(key).directory(directory,key);
        }
    }

    public static synchronized void open(MinecraftServer server, ISaveHandler storage) throws IOException {
        if (active != null || pending != null) throw new IllegalStateException("Another save is active");
        Path directory = ((DirectoryAccess)storage).dimensions$directory().toPath();
        if (sources.isEmpty() && definitions.isEmpty() && Files.notExists(directory.resolve("fish-dimensions.tsv"),java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
        if (!(storage instanceof AnvilSaveHandler) || server.worldServers.length != 4)
            throw new IOException("Unsupported storage or dimension layout");
        storage.checkSessionLock();
        var catalog = DimensionManifest.load(directory,reserved,Identifier::parse);
        if (catalog.entries().containsKey(PlayerTravel.OVERWORLD)) throw new IOException("Reserved dimension in save");
        var blocked = ((RegistryPreservation.Access)storage).highway$preservation().prepare(directory,catalog.entries());
        Map<Identifier,ChunkGeneratorFactory> factories = new LinkedHashMap<>();
        var opened = new ArrayList<ChunkGeneratorFactory>();
        try {
            var layouts = new HashMap<Identifier,DimensionManifest.Layout>();
            for (Source source : sources) {
                var loaded = Map.copyOf(source.load(directory));
                opened.addAll(loaded.values());
                for (var entry : loaded.entrySet()) {
                    var key = entry.getKey();
                    if (blocked.contains(key)) {
                        entry.getValue().close();
                        continue;
                    }
                    if (key.equals(PlayerTravel.OVERWORLD)) throw new IOException("Reserved dimension "+key);
                    if (factories.putIfAbsent(key,entry.getValue()) != null) throw new IOException("Duplicate dimension "+key);
                    layouts.put(key,entry.getValue().layout());
                }
            }
            var upgrade = new HashSet<Identifier>();
            for (var key : factories.keySet()) {
                if (policy(key)==UpgradePolicy.NEW_CHUNKS_ONLY) upgrade.add(key);
            }
            var snapshots = new DimensionSnapshots(directory);
            var hashes = new LinkedHashMap<Identifier,String>();
            catalog.entries().forEach((key,entry) -> {
                if (!blocked.contains(key) && !entry.snapshot().isEmpty()) hashes.put(key,entry.snapshot());
            });
            for (var pair : definitions.entrySet()) {
                var key = pair.getKey();
                if (blocked.contains(key)) continue;
                var saved = catalog.entries().get(key);
                if (saved!=null && saved.snapshot().isEmpty())
                    throw new IOException("Cannot replace a code-only dimension without migration: "+key);
                if (saved!=null && policy(key)==UpgradePolicy.KEEP_EXISTING) continue;
                var next = pair.getValue().create(directory);
                if (!next.key().equals(key)) throw new IOException("Wrong definition for "+key);
                if (saved!=null) {
                    var old = snapshots.load(key,saved.snapshot());
                    if (!old.layout(saved.snapshot()).equals(saved.layout())) throw new IOException("Snapshot layout mismatch "+key);
                    if (old.sameConfiguration(next)) continue;
                    old.checkUpgrade(next);
                    upgrade.add(key);
                }
                hashes.put(key,snapshots.stage(next));
            }
            var codecTable = worldgenTypes();
            for (var pair : hashes.entrySet()) {
                var key = pair.getKey();
                if (factories.containsKey(key)) throw new IOException("Duplicate dimension "+key);
                var definition = snapshots.load(key,pair.getValue());
                var layout = definition.layout(pair.getValue());
                var saved = catalog.entries().get(key);
                if (saved!=null && !upgrade.contains(key) && !saved.layout().equals(layout)) throw new IOException("Snapshot layout mismatch "+key);
                var missing = org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks
                        .findMissingCodec(definition.resources(), codecTable);
                if (missing.isPresent()) {
                    if (saved==null || upgrade.contains(key))
                        throw new IOException("Missing worldgen codec "+missing.get()+" for "+key);
                    System.getLogger(Dimensions.class.getName()).log(System.Logger.Level.WARNING,
                            "Dimension offline (missing codec "+missing.get()+"): "+key);
                    continue;
                }
                var factory = definition.factory(layout,codecTable);
                opened.add(factory);
                factories.put(key,factory);
                layouts.put(key,layout);
            }
            var plan = catalog.reconcile(layouts,hashes,upgrade);
            plan.entries().forEach((key,entry) -> {
                if (!factories.containsKey(key)) System.getLogger(Dimensions.class.getName()).log(
                        System.Logger.Level.WARNING,"Dimension offline: "+key+" (reserved ID "+entry.id()+")");
            });
            Map<Integer,Identifier> keys = new TreeMap<>();
            plan.ids().forEach((key,id) -> keys.put(id,key));
            var ids = List.copyOf(keys.keySet());
            var layout = new Layout(server,Thread.currentThread(),storage,directory,ids,Map.copyOf(keys),Map.copyOf(factories),plan.entries(),new DimensionIO(directory));
            pending = new Pending(layout,plan,snapshots,server.worldServers,server.timeOfLastDimensionTick);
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
            for (var id : layout.ids) {
                var key = layout.keys.get(id);
                layout.factories.get(key).bind(seed,!layout.entries.get(key).history().isEmpty());
            }
            if (Boolean.getBoolean("fish.highway.terrainPrefetch")) prefetch = new TerrainPrefetch(layout);
            layout.storage.checkSessionLock();
            candidate.snapshots.publish();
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
            layout.io.close();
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
        PlayerTravel.stop();
        var previous = prefetch;
        prefetch = null;
        try (var io = layout.io) {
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
        public final DimensionManifest.Entry entry;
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
        public net.minecraft.world.level.dimension.DimensionType dimensionType() {
            return factory == null ? null : factory.dimensionType();
        }

        Provider(int id, Identifier key, ChunkGeneratorFactory factory, BiomeGenBase fallback, DimensionEnvironment environment, DimensionManifest.Layout layout) {
            super(id,key.toString());
            this.factory = factory;
            this.entry = factory==null ? null : Objects.requireNonNull(active.entries.get(key));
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

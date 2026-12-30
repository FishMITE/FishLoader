package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.Biome;
import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.BiomeLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.WorldgenPipeline;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain.MaterialConditionTypes;

import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorTypes;
import net.minecraft.world.level.levelgen.placement.PlacementModifierTypes;
import net.minecraft.world.level.levelgen.feature.FeatureTypes;

import com.google.gson.*;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.structure.TemplateNbt;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.moddedmite.fishloader.builtin.highway.api.DataMapLayers;
import net.minecraft.resources.*;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.moddedmite.fishloader.api.Loader;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.data.*;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.carver.*;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.feature.stateproviders.*;
import net.minecraft.world.level.levelgen.placement.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.JsonFields.*;

/** One publisher per host palette. Pack roots contain data/, highest priority last. */
public final class WorldgenPacks<S> {
    public record Terrain<S>(Settings settings, NoiseRouter router, HeightRange heights, Optional<S> fluid,
                             MaterialRules.Rule<S> materials, Function<Aquifer.FluidPicker,Aquifer> aquifers,
                             ChunkTerrainBuilder.SurfaceContext surface) {
        public Terrain(Settings settings, NoiseRouter router, HeightRange heights, Optional<S> fluid,
                       MaterialRules.Rule<S> materials, Function<Aquifer.FluidPicker,Aquifer> aquifers) {
            this(settings, router, heights, fluid, materials, aquifers, ChunkTerrainBuilder.SurfaceContext.DEFAULT);
        }
        public ChunkTerrainBuilder<S> builder(ChunkTerrainBuilder.Palette<S> palette,
                                               ChunkTerrainBuilder.Biomes biomes, int lavaLevel) {
            var resolved = new ChunkTerrainBuilder.Palette<>(palette.air(), fluid.orElse(palette.water()),
                    palette.lava(),palette.rock(),palette.solid(),palette.uncarvable());
            var picker = Aquifer.FluidPicker.global(settings.seaLevel(),lavaLevel);
            return new ChunkTerrainBuilder<>(router.finalDensity(),aquifers.apply(picker),resolved,biomes,materials,surface);
        }
    }
    public record Snapshot<S>(HolderLookup.Provider lookup, DensityLibrary.Snapshot densities,
                              BiomeLibrary<Biome> biomes, FeatureSorter<S,Identifier> features,
                              Map<Identifier,Terrain<S>> terrain, Map<Identifier,StructureSet<S,Identifier>> structureSets,
                              Map<Identifier,List<WorldCarver>> biomeCarvers,
                              Map<Identifier,ChunkGenerator<S,Identifier,NBTTagCompound>> generators,
                              PlacementContext.BlockInfo<S> blockInfo,
                              Map<Identifier,Snapshot<S>> seedOverrides) {
        public Snapshot(HolderLookup.Provider lookup, DensityLibrary.Snapshot densities,
                        BiomeLibrary<Biome> biomes, FeatureSorter<S,Identifier> features,
                        Map<Identifier,Terrain<S>> terrain, Map<Identifier,StructureSet<S,Identifier>> structureSets,
                        Map<Identifier,List<WorldCarver>> biomeCarvers,
                        Map<Identifier,ChunkGenerator<S,Identifier,NBTTagCompound>> generators) {
            this(lookup, densities, biomes, features, terrain, structureSets, biomeCarvers, generators, null, Map.of());
        }
        public Snapshot(HolderLookup.Provider lookup, DensityLibrary.Snapshot densities,
                        BiomeLibrary<Biome> biomes, FeatureSorter<S,Identifier> features,
                        Map<Identifier,Terrain<S>> terrain, Map<Identifier,StructureSet<S,Identifier>> structureSets,
                        Map<Identifier,List<WorldCarver>> biomeCarvers,
                        Map<Identifier,ChunkGenerator<S,Identifier,NBTTagCompound>> generators,
                        PlacementContext.BlockInfo<S> blockInfo) {
            this(lookup, densities, biomes, features, terrain, structureSets, biomeCarvers, generators, blockInfo, Map.of());
        }
        public List<StructureSet<S,Identifier>> structures() { return List.copyOf(structureSets.values()); }
        public List<StructureSet<S,Identifier>> structures(Identifier dimension) {
            var stem = lookup.registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
            return stem.structureSets().stream().map(key -> require(structureSets,key)).toList();
        }

        public ChunkGenerator<S,Identifier,NBTTagCompound> createGenerator(Identifier dimension,
                List<S> states,ChunkTerrainBuilder.Palette<S> palette,int lavaLevel) {
            var overridden = seedOverrides.get(dimension);
            if (overridden != null) return overridden.createGenerator(dimension, states, palette, lavaLevel);
            var custom = generators.get(dimension);
            return custom!=null ? custom : new NoiseBasedChunkGenerator<>(this,dimension,states,palette,lavaLevel);
        }
        /** Bind all stages to this snapshot. Each call owns its terrain and biome caches. */
        public WorldgenPipeline<S,Identifier> pipeline(Identifier settingsId, JsonObject biomeSource,
                MemoryRegion<S> region, ChunkTerrainBuilder.Palette<S> palette, int lavaLevel) {
            var config = settings(settingsId);
            if (!config.heights().equals(region.heights()))
                throw new IllegalArgumentException("Region height does not match "+settingsId);
            return new PipelineInput<>(densities.randomState().seed(),region.heights(),config,biomes.decode(biomeSource),
                    biomeCarvers,structures(),features,blockInfo).create(region,palette,lavaLevel);
        }

        public WorldgenPipeline<S,Identifier> pipeline(Identifier dimension, MemoryRegion<S> region,
                ChunkTerrainBuilder.Palette<S> palette, int lavaLevel) {
            return pipelineInput(dimension).create(region,palette,lavaLevel);
        }

        /** Extract on the owning thread. Audit extension callbacks separately before dispatch. */
        public PipelineInput<S> pipelineInput(Identifier dimension) {
            var overridden = seedOverrides.get(dimension);
            if (overridden != null) return overridden.pipelineInput(dimension);
            var stem = lookup.registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
            var type = lookup.registryOrThrow(DIMENSION_TYPE.key()).getValueOrThrow(stem.type());
            var generator = stem.generator();
            return new PipelineInput<>(densities.randomState().seed(),new HeightRange(type.minY(),type.height()),
                    settings(generator.settings()),
                    biomes.decode(generator.biomeSource().toJson()),biomeCarvers,
                    structures(dimension),features,blockInfo);
        }

        public WorldCarver.Sources carvers(NoiseBiomeResolver<Identifier> source) {
            return (x,z) -> require(biomeCarvers,source.getNoiseBiome(x*4,0,z*4));
        }
        public Snapshot {
            generators = Map.copyOf(generators);
            biomeCarvers = Map.copyOf(biomeCarvers);
            terrain = Map.copyOf(terrain);
            structureSets = Collections.unmodifiableMap(new LinkedHashMap<>(structureSets));
            seedOverrides = Map.copyOf(seedOverrides);
        }
        public Terrain<S> settings(Identifier id) {
            var result = terrain.get(id);
            if (result == null) throw new IllegalArgumentException("Missing noise settings " + id);
            return result;
        }
    }

    /** No registry lookup, pack session or generator map is retained by this input. */
    public record PipelineInput<S>(long seed, HeightRange physical, Terrain<S> config, BiomeLibrary.BiomeSource biomeSource,
            Map<Identifier,List<WorldCarver>> carvers, List<StructureSet<S,Identifier>> structures,
            FeatureSorter<S,Identifier> features, PlacementContext.BlockInfo<S> blockInfo) {
        public PipelineInput(long seed, HeightRange physical, Terrain<S> config, BiomeLibrary.BiomeSource biomeSource,
                Map<Identifier,List<WorldCarver>> carvers, List<StructureSet<S,Identifier>> structures,
                FeatureSorter<S,Identifier> features) {
            this(seed, physical, config, biomeSource, carvers, structures, features, null);
        }
        public PipelineInput {
            carvers = Map.copyOf(carvers);
            structures = List.copyOf(structures);
        }

        public WorldgenPipeline<S,Identifier> create(MemoryRegion<S> region,
                ChunkTerrainBuilder.Palette<S> palette, int lavaLevel) {
            if (!physical.equals(region.heights())) throw new IllegalArgumentException("Physical height mismatch");
            var sampler = config.router().createClimateSampler();
            var source = biomeSource.createResolver(sampler);
            var heights = region.heights();
            var builder = config.builder(palette,(x,y,z) -> source.getNoiseBiome(x >> 2,y >> 2,z >> 2),lavaLevel);
            var pipeline = new WorldgenPipeline<>(seed,region,source,builder,
                    (x,z) -> require(carvers,source.getNoiseBiome(x*4,0,z*4)),structures,features,config.heights(),
                    c -> biomeSource.createResolverForChunk(sampler,c.x()*4,heights.getMinSectionY()*4,c.z()*4,
                            4,heights.getSectionsCount()*4,4));
            if (blockInfo != null) pipeline.withBlockInfo(blockInfo);
            return pipeline;
        }
    }

    private final Function<Identifier,S> states;
    private final BiFunction<Identifier,Map<String,String>,S> templateStates;
    private final DensityTypes densityTypes;
    private final Map<Identifier,StructureTemplate<S>> templates;
    private final Codec<StructureProcessorTypes.Definition<S>> processorTypes;
    private final Codec<PlacementModifierTypes.Definition<S>> modifierTypes;
    private final Codec<FeatureTypes.Definition<S>> featureTypes;
    private final Codec<MaterialCondition> conditions;
    private final Codec<BiomeLibrary.Definition> biomeTypes;
    private final Codec<WorldgenTypes.Carver> carverTypes;
    private final Codec<WorldgenTypes.Placement> placementTypes;
    private final Codec<WorldgenTypes.Generator<S>> generatorTypes;
    private volatile Snapshot<S> current;
    private final Map<Identifier,DataMapType<?,?>> localMaps = new LinkedHashMap<>();
    private PlacementContext.BlockInfo<S> blockInfo;

    public synchronized WorldgenPacks<S> withBlockInfo(PlacementContext.BlockInfo<S> info) {
        this.blockInfo = Objects.requireNonNull(info);
        return this;
    }

    /** Explicit declarations also work in offline tools without the game bootstrap. */
    public synchronized WorldgenPacks<S> withDataMap(DataMapType<?,?> type) {
        if (TYPES.stream().noneMatch(t -> t.key().equals(type.registryKey())))
            throw new IllegalArgumentException("Unknown world registry " + type.registryKey());
        var previous = localMaps.putIfAbsent(DataMapLayers.path(type), type);
        if (previous != null && previous != type) throw new IllegalArgumentException("Duplicate map " + type.id());
        return this;
    }

    private static <R,T> void collectLayer(HolderLookup.Provider lookup, DataMapType<R,T> type,
            Map<Identifier,DataMapLayers.Layer<?,?>> layers, List<MappedRegistry<?>> owners) {
        var registry = (MappedRegistry<R>) lookup.registryOrThrow(type.registryKey());
        if (!owners.contains(registry)) owners.add(registry);
        layers.put(DataMapLayers.path(type), new DataMapLayers.Layer<>(registry, type));
    }

    private Map<Identifier,DataMapType<?,?>> mapTypes() {
        var types = new LinkedHashMap<>(localMaps);
        for (var type : DataMapLayers.dynamic()) {
            var old = types.putIfAbsent(DataMapLayers.path(type), type);
            if (old != null && old != type) throw new IllegalArgumentException("Duplicate map " + type.id());
        }
        return types;
    }

    private static ConditionalOps<JsonElement> mapOps(HolderLookup.Provider lookup,ICondition.IContext context) {
        var combined = lookup.withFallback((HolderLookup.Provider) context.registries());
        return new ConditionalOps<>(JsonOps.INSTANCE,combined,new ReloadConditions(combined,context::isModLoaded));
    }

    private Map<Identifier,List<Node>> readMaps(HolderLookup.Provider lookup, List<Pack> packs, ICondition.IContext context,
                                               ConditionDiagnostics report) throws IOException {
        var ids = new TreeSet<>(mapTypes().keySet());
        var result = new TreeMap<Identifier,List<Node>>();
        if (ids.isEmpty()) return result;
        var ops = mapOps(lookup,context);
        for (var pack : packs.stream().sorted(Comparator.comparingInt(Pack::priority)).toList()) {
            for (var id : ids) {
                Path file = pack.data();
                for (var part : (id.getNamespace()+"/data_maps/"+id.getPath()+".json").split("/", -1)) {
                    if (part.isEmpty() || part.equals("..") || part.equals(".")) throw new IOException("Invalid path " + id);
                    file = file.resolve(part);
                    if (Files.isSymbolicLink(file)) throw new IOException("Linked data map " + file);
                }
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                try (var reader = Files.newBufferedReader(file)) {
                    report.filter(ops, JsonParser.parseReader(reader), pack.name(), "data_maps", id, file.toString())
                            .ifPresent(body -> result.computeIfAbsent(id,k -> new ArrayList<>()).add(new Node(body)));
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException("Pack " + pack.name() + " " + file + ": " + e.getMessage(), e);
                }
            }
        }
        return result;
    }

    private void applyMaps(HolderLookup.Provider lookup, Map<Identifier,List<Node>> maps, ICondition.IContext context) {
        var types = mapTypes();
        if (!types.keySet().containsAll(maps.keySet())) throw new IllegalArgumentException("Missing saved data map type");
        if (types.isEmpty()) return;
        var layers = new TreeMap<Identifier,DataMapLayers.Layer<?,?>>();
        var owners = new ArrayList<MappedRegistry<?>>();
        types.values().forEach(t -> collectLayer(lookup, t, layers, owners));
        var ops = mapOps(lookup,context);
        var storage = new MappedRegistry.DataMaps<>(owners);
        maps.forEach((id,values) -> values.forEach(body -> layers.get(id).apply(ops,body.json())));
        var batch = new MappedRegistry.DataMaps.Batch();
        layers.values().forEach(layer -> layer.stage(batch));
        storage.publish(batch);
    }

    public WorldgenPacks(Function<Identifier,S> states, Supplier<DensityTypes> types) {
        this(states,types,Map.of());
    }

    public WorldgenPacks(Function<Identifier,S> states, Supplier<DensityTypes> types,
                         Map<Identifier,StructureTemplate<S>> templates) {
        this(states,types,templates,new MaterialConditionTypes());
    }

    public WorldgenPacks(Function<Identifier,S> states, Supplier<DensityTypes> types,
                         Map<Identifier,StructureTemplate<S>> templates, MaterialConditionTypes conditions) {
        this(states,types,templates,conditions,new FeatureTypes<>());
    }

    public WorldgenPacks(Function<Identifier,S> states, Supplier<DensityTypes> types,
                         Map<Identifier,StructureTemplate<S>> templates, MaterialConditionTypes conditions,
                         FeatureTypes<S> features) {
        this(states,types,templates,conditions,features,new PlacementModifierTypes<>());
    }

    public WorldgenPacks(Function<Identifier,S> states, Supplier<DensityTypes> types,
                         Map<Identifier,StructureTemplate<S>> templates, MaterialConditionTypes conditions,
                         FeatureTypes<S> features, PlacementModifierTypes<S> modifiers) {
        this(states,types,templates,conditions,features,modifiers,new StructureProcessorTypes<>());
    }

    public WorldgenPacks(Function<Identifier,S> states, Supplier<DensityTypes> types,
                         Map<Identifier,StructureTemplate<S>> templates, MaterialConditionTypes conditions,
                         FeatureTypes<S> features, PlacementModifierTypes<S> modifiers, StructureProcessorTypes<S> processors) {
        this(states,types,templates,conditions,features,modifiers,processors,new BiomeLibrary.Types());
    }

    public WorldgenPacks(Function<Identifier,S> states, Supplier<DensityTypes> types,
                         Map<Identifier,StructureTemplate<S>> templates, MaterialConditionTypes conditions,
                         FeatureTypes<S> features, PlacementModifierTypes<S> modifiers, StructureProcessorTypes<S> processors,
                         BiomeLibrary.Types biomeTypes) {
        this(states,templates,new WorldgenTypes<>(types.get(),biomeTypes,conditions,features,modifiers,processors));
    }

    public WorldgenPacks(Function<Identifier,S> states,Map<Identifier,StructureTemplate<S>> templates,WorldgenTypes<S> types) {
        this(states,templates,types,(id,properties) -> {
            if (!properties.isEmpty()) throw new IllegalArgumentException("Missing property resolver for "+id);
            return states.apply(id);
        });
    }

    public WorldgenPacks(Function<Identifier,S> states,Map<Identifier,StructureTemplate<S>> templates,
                         WorldgenTypes<S> types,BiFunction<Identifier,Map<String,String>,S> templateStates) {
        this.templateStates = Objects.requireNonNull(templateStates);
        this.biomeTypes = types.biomes.freeze();
        this.processorTypes = types.processors.freeze();
        this.modifierTypes = types.modifiers.freeze();
        this.featureTypes = types.features.freeze();
        this.conditions = types.conditions.freeze();
        this.carverTypes = types.carvers.freeze();
        this.placementTypes = types.placements.freeze();
        this.generatorTypes = types.generators.freeze();
        this.templates = Map.copyOf(templates);
        this.states = states;
        this.densityTypes = types.densities.freeze();
    }

    public Snapshot<S> current() {
        var snapshot = current;
        if (snapshot == null) throw new IllegalStateException("No worldgen pack loaded");
        return snapshot;
    }

    private static ICondition.IContext runtimeConditions() {
        var lookup = HolderLookup.Provider.builtins();
        // Standalone pack checks have no game loader. They can supply their own context.
        if (lookup == HolderLookup.Provider.EMPTY) return ICondition.IContext.EMPTY;
        return new ReloadConditions(lookup, Loader.getInstance()::hasMod);
    }

    public Snapshot<S> reload(long seed, WorldgenRandom.Algorithm algorithm, List<Path> roots) throws IOException {
        return reload(seed, algorithm, roots, runtimeConditions());
    }

    public synchronized Snapshot<S> reload(long seed, WorldgenRandom.Algorithm algorithm, List<Path> roots,
                                           ICondition.IContext context) throws IOException {
        var packs = new ArrayList<Pack>();
        for (var root : roots) packs.add(new Pack(root.toString(),root.resolve("data"),packs.size()));
        var next = build(seed,algorithm,packs,context).snapshot();
        current = next;
        return next;
    }

    public record Pack(String name, Path data, int priority) {
        public Pack {
            Objects.requireNonNull(name);
            Objects.requireNonNull(data);
        }
    }

    /** Mod roots from FishLoader.dataRoots() share priority. Save pack roots are ordered low to high. */
    public static List<Pack> discover(Map<String,List<Path>> roots, Set<String> enabled, List<Path> savePacks) {
        var packs = new ArrayList<Pack>();
        for (String mod : new TreeSet<>(enabled)) {
            var paths = roots.get(mod);
            if (paths == null) throw new IllegalArgumentException("Missing data root for "+mod);
            for (Path data : paths) packs.add(new Pack(mod,data,0));
        }
        int priority = 0;
        for (Path root : savePacks) packs.add(new Pack(root.toString(),root.resolve("data"),++priority));
        return List.copyOf(packs);
    }

    public record Resource(Type<?> type, Identifier id) {}
    public record Origin(Pack pack, Path file) {}
    public record Loaded<S>(Snapshot<S> snapshot, Map<Resource,List<Origin>> history) {
        public Loaded { history = Collections.unmodifiableMap(new LinkedHashMap<>(history)); }
    }

    /** One instance per save. Validation runs before publication, independently of the legacy current(). */
    public final class Session implements AutoCloseable {
        private final long seed;
        private final WorldgenRandom.Algorithm algorithm;
        private Loaded<S> active;
        private boolean closed;

        private Session(long seed, WorldgenRandom.Algorithm algorithm) {
            this.seed = seed;
            this.algorithm = Objects.requireNonNull(algorithm);
        }

        public Loaded<S> load(List<Pack> packs, Consumer<Loaded<S>> validate) throws IOException {
            return load(packs, runtimeConditions(), validate);
        }

        public synchronized Loaded<S> load(List<Pack> packs, ICondition.IContext context,
                                           Consumer<Loaded<S>> validate) throws IOException {
            if (closed) throw new IllegalStateException("Closed worldgen session");
            var candidate = build(seed,algorithm,packs,context);
            validate.accept(candidate);
            if (closed) throw new IllegalStateException("Closed worldgen session");
            active = candidate;
            return candidate;
        }

        public synchronized Loaded<S> current() {
            if (active == null) throw new IllegalStateException("No active worldgen snapshot");
            return active;
        }

        @Override public synchronized void close() {
            closed = true;
            active = null;
        }
    }

    public Session session(long seed, WorldgenRandom.Algorithm algorithm) {
        return new Session(seed,algorithm);
    }

    private static void index(Map<Resource,List<Origin>> history, Type<?> type, Identifier id,
                              Pack pack, Path file) throws IOException {
        var list = history.computeIfAbsent(new Resource(type,id),key -> new ArrayList<>());
        if (!list.isEmpty() && list.getLast().pack().priority() == pack.priority())
            throw new IOException("Duplicate "+type.key()+" ["+id+"] "+list.getLast()+" and "+pack.name()+" "+file);
        list.add(new Origin(pack,file));
    }

    private record Document(Path path, JsonElement body) {}

    private synchronized Loaded<S> build(long seed, WorldgenRandom.Algorithm algorithm, List<Pack> packs,
                                         ICondition.IContext context) throws IOException {
        var report = new ConditionDiagnostics(true);
        try {
            var result = readPacks(seed, algorithm, packs, context, report);
            report.finish(null, new Gson()::toJson);
            return result;
        } catch (IOException | RuntimeException error) {
            report.finish(error, new Gson()::toJson);
            throw error;
        }
    }

    private Loaded<S> readPacks(long seed, WorldgenRandom.Algorithm algorithm, List<Pack> packs,
                                ICondition.IContext context, ConditionDiagnostics report) throws IOException {
        var selected = select(packs,context,report);
        var history = selected.history;
        var files = selected.files;
        var binary = new LinkedHashMap<Identifier,TemplateSource<S>>();
        selected.binary.forEach((id,path) -> binary.put(id,states -> StructureTemplate.load(states,path)));
        try {
            var snapshot = decode(seed,algorithm,files,binary,BiomeEdits::plan, HighwayResourceManager.worldgenTags(selected.tags));
            applyMaps(snapshot.lookup(),readMaps(snapshot.lookup(),packs,context,report),context);
            return new Loaded<>(snapshot, history);
        } catch (RuntimeException e) {
            var message = String.valueOf(e.getMessage());
            for (var origins : history.values()) {
                var origin = origins.getLast();
                if (message.contains(origin.file().toString()))
                    throw new IllegalArgumentException("Pack "+origin.pack().name()+" "+message,e);
            }
            throw e;
        }
    }

    private record Selection(Map<Type<?>,Map<Identifier,Document>> files, Map<Identifier,Path> binary,
                             Map<Resource,List<Origin>> history, Map<Identifier,List<String>> tags) {}

    private static Selection select(List<Pack> packs,ICondition.IContext context,ConditionDiagnostics report) throws IOException {
        var ops = new ConditionalOps<>(JsonOps.INSTANCE, (HolderLookup.Provider) context.registries(), context);
        var history = new LinkedHashMap<Resource,List<Origin>>();
        var tags = new TreeMap<Identifier,List<String>>();
        var files = new LinkedHashMap<Type<?>,Map<Identifier,Document>>();
        for (var type : TYPES) files.put(type,new TreeMap<>(Comparator.comparing(Identifier::toString)));
        var binary = new LinkedHashMap<Identifier,Path>();
        for (Pack pack : packs.stream().sorted(Comparator.comparingInt(Pack::priority)).toList()) {
            Path data = pack.data();
            if (!Files.isDirectory(data,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Missing data directory "+pack);
            try (var paths = Files.walk(data)) {
                for (Path file : paths.filter(p -> Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                    Path relative = data.relativize(file);
                    if (relative.getNameCount() >= 3 && relative.getName(1).toString().equals("structure")
                            && relative.toString().endsWith(".nbt")) {
                        String name = relative.subpath(2,relative.getNameCount()).toString().replace('\\','/');
                        var id = Identifier.parse(relative.getName(0)+":"+name.substring(0,name.length()-4));
                        index(history,TEMPLATE,id,pack,file);
                        binary.put(id,file);
                        files.get(TEMPLATE).remove(id);
                        continue;
                    }
                    if (relative.getNameCount() < 3 || !relative.toString().endsWith(".json")) continue;
                    if (relative.getName(1).toString().equals("tags")) {
                        String name = relative.subpath(1, relative.getNameCount()).toString().replace('\\', '/');
                        if (TYPES.stream().anyMatch(type -> name.startsWith("tags/" + type.key().identifier().getPath() + "/"))) {
                            var id = Identifier.fromNamespaceAndPath(relative.getName(0).toString(), name);
                            tags.computeIfAbsent(id, ignored -> new ArrayList<>()).add(Files.readString(file));
                        }
                        continue;
                    }
                    int start = relative.getName(1).toString().equals("worldgen") ? 3 : 2;
                    if (relative.getNameCount() <= start) continue;
                    String dir = relative.subpath(1,start).toString().replace('\\','/');
                    for (var type : TYPES) if (type.key().identifier().getPath().equals(dir)) {
                        String name = relative.subpath(start,relative.getNameCount()).toString().replace('\\','/');
                        var id = Identifier.parse(relative.getName(0)+":"+name.substring(0,name.length()-5));
                        // Decide eligibility before recording history or replacing a lower-priority JSON/NBT entry.
                        JsonElement body;
                        try (var reader = Files.newBufferedReader(file)) {
                            var active = report.filter(ops, JsonParser.parseReader(reader), pack.name(), dir, id, file.toString());
                            if (active.isEmpty()) continue;
                            body = active.get();
                        } catch (RuntimeException e) {
                            throw new IllegalArgumentException("Pack "+pack.name()+" "+file+" ["+id+"] "+e.getMessage(),e);
                        }
                        index(history,type,id,pack,file);
                        if (type == TEMPLATE) {
                            binary.remove(id);
                        }
                        files.get(type).put(id,new Document(file,body));
                    }
                }
            }
        }
        history.replaceAll((key,list) -> List.copyOf(list));
        return new Selection(files,binary,history,tags);
    }

    @FunctionalInterface
    private interface TemplateSource<S> {
        StructureTemplate<S> load(BiFunction<Identifier,Map<String,String>,S> states) throws IOException;
    }

    private static final BiomeEdits.Plan EMPTY_BIOME_PLAN = new BiomeEdits.Plan(List.of(), List.of());

    public record SavedBiomeEdit(int step, Identifier id, boolean add, String origin) {
        public static final Codec<SavedBiomeEdit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("step").forGetter(SavedBiomeEdit::step),
                Identifier.CODEC.fieldOf("id").forGetter(SavedBiomeEdit::id),
                Codec.BOOL.fieldOf("add").forGetter(SavedBiomeEdit::add),
                Codec.STRING.fieldOf("origin").forGetter(SavedBiomeEdit::origin)
        ).apply(i, SavedBiomeEdit::new));

        public BiomeEdits.Edit toEdit() { return new BiomeEdits.Edit(step, id, add, origin); }
        public static SavedBiomeEdit from(BiomeEdits.Edit edit) {
            return new SavedBiomeEdit(edit.step(), edit.id(), edit.add(), edit.origin());
        }
    }

    public record SavedBiomePlan(List<SavedBiomeEdit> features, List<SavedBiomeEdit> carvers) {
        public SavedBiomePlan {
            features = List.copyOf(features);
            carvers = List.copyOf(carvers);
        }

        public static final Codec<SavedBiomePlan> CODEC = RecordCodecBuilder.create(i -> i.group(
                SavedBiomeEdit.CODEC.listOf().optionalFieldOf("features", List.of()).forGetter(SavedBiomePlan::features),
                SavedBiomeEdit.CODEC.listOf().optionalFieldOf("carvers", List.of()).forGetter(SavedBiomePlan::carvers)
        ).apply(i, SavedBiomePlan::new));

        public BiomeEdits.Plan toPlan() {
            return new BiomeEdits.Plan(
                    features.stream().map(SavedBiomeEdit::toEdit).toList(),
                    carvers.stream().map(SavedBiomeEdit::toEdit).toList());
        }

        public static SavedBiomePlan from(BiomeEdits.Plan plan) {
            return new SavedBiomePlan(
                    plan.features().stream().map(SavedBiomeEdit::from).toList(),
                    plan.carvers().stream().map(SavedBiomeEdit::from).toList());
        }
    }

    /** Winning documents after priority and condition filtering. No source path or executable callback is persisted. */
    public record SavedPack(Map<Identifier,Map<Identifier,Node>> registries, Map<Identifier,String> templates,
                            Map<Identifier,List<Node>> maps, Map<Identifier,SavedBiomePlan> biomeModifiers,
                            Map<Identifier,List<String>> tags) {
        public SavedPack(Map<Identifier,Map<Identifier,Node>> registries, Map<Identifier,String> templates,
                         Map<Identifier,List<Node>> maps) {
            this(registries, templates, maps, Map.of(), Map.of());
        }

        public SavedPack {
            var tagStacks = new TreeMap<Identifier,List<String>>();
            tags.forEach((key,values) -> tagStacks.put(key,List.copyOf(values)));
            tags = Collections.unmodifiableMap(tagStacks);
            var tables = new TreeMap<Identifier,Map<Identifier,Node>>();
            registries.forEach((key,values) -> tables.put(key,Collections.unmodifiableMap(new TreeMap<>(values))));
            registries = Collections.unmodifiableMap(tables);
            templates = Collections.unmodifiableMap(new TreeMap<>(templates));
            var layers = new TreeMap<Identifier,List<Node>>();
            maps.forEach((key,values) -> layers.put(key,List.copyOf(values)));
            maps = Collections.unmodifiableMap(layers);
            biomeModifiers = Collections.unmodifiableMap(new TreeMap<>(biomeModifiers));
        }

        public static final Codec<SavedPack> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Identifier.CODEC,Codec.unboundedMap(Identifier.CODEC,Node.CODEC))
                        .fieldOf("registries").forGetter(SavedPack::registries),
                Codec.unboundedMap(Identifier.CODEC,Codec.STRING).fieldOf("templates").forGetter(SavedPack::templates),
                Codec.unboundedMap(Identifier.CODEC,Node.CODEC.listOf()).fieldOf("data_maps").forGetter(SavedPack::maps),
                Codec.unboundedMap(Identifier.CODEC,SavedBiomePlan.CODEC)
                        .optionalFieldOf("biome_modifiers", Map.of()).forGetter(SavedPack::biomeModifiers),
                Codec.unboundedMap(Identifier.CODEC,Codec.STRING.listOf())
                        .optionalFieldOf("tags", Map.of()).forGetter(SavedPack::tags)
        ).apply(i,SavedPack::new));

        public <V> V get(Type<V> type,Identifier id) {
            var node = registries.getOrDefault(type.key().identifier(),Map.of()).get(id);
            if (node==null) throw new IllegalArgumentException("Missing "+type.key()+" "+id);
            return type.codec().parse(JsonOps.INSTANCE,node.json()).getOrThrow(IllegalArgumentException::new);
        }
    }

    public SavedPack capture(List<Pack> packs, Identifier dimension) throws IOException {
        var report = new ConditionDiagnostics(true);
        var context = runtimeConditions();
        try {
            var selected = select(packs,context,report);
            // Do not require another dimension's generator codec to reopen this one.
            selected.files.get(LEVEL_STEM).keySet().retainAll(Set.of(dimension));
            var lookup = lookup(selected.files, HighwayResourceManager.worldgenTags(selected.tags));
            lookup.registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
            var placedKeys = selected.files.get(PLACED).keySet();
            var carverKeys = selected.files.get(CARVER).keySet();
            var biomeModifiers = new TreeMap<Identifier,SavedBiomePlan>();
            for (var biomeId : selected.files.get(BIOME).keySet()) {
                var plan = BiomeEdits.plan(biomeId);
                if (plan.features().isEmpty() && plan.carvers().isEmpty()) continue;
                for (var edit : plan.features()) {
                    if (edit.add() && !placedKeys.contains(edit.id()))
                        throw new IllegalArgumentException(edit.origin() + " biome " + biomeId + " missing reference " + edit.id());
                }
                for (var edit : plan.carvers()) {
                    if (edit.add() && !carverKeys.contains(edit.id()))
                        throw new IllegalArgumentException(edit.origin() + " biome " + biomeId + " missing reference " + edit.id());
                }
                biomeModifiers.put(biomeId, SavedBiomePlan.from(plan));
            }
            var values = new TreeMap<Identifier,Map<Identifier,Node>>();
            selected.files.forEach((type,files) -> {
                var entries = new TreeMap<Identifier,Node>();
                files.forEach((id,doc) -> entries.put(id,new Node(doc.body)));
                if (!entries.isEmpty()) values.put(type.key().identifier(),entries);
            });
            var binary = new TreeMap<Identifier,String>();
            for (var entry : selected.binary.entrySet()) {
                if (Files.size(entry.getValue())>(8L<<20)) throw new IOException("Oversized template "+entry.getKey());
                binary.put(entry.getKey(),Base64.getEncoder().encodeToString(Files.readAllBytes(entry.getValue())));
            }
            var result = new SavedPack(values,binary,readMaps(lookup,packs,context,report),biomeModifiers,selected.tags);
            report.finish(null,new Gson()::toJson);
            return result;
        } catch (IOException | RuntimeException failure) {
            report.finish(failure,new Gson()::toJson);
            throw failure;
        }
    }

    public static Optional<String> findMissingCodec(SavedPack saved, WorldgenTypes<?> types) {
        for (var node : saved.registries().getOrDefault(LEVEL_STEM.key().identifier(), Map.of()).values()) {
            var gen = node.json().getAsJsonObject().getAsJsonObject("generator");
            var genId = Identifier.parse(gen.get("type").getAsString());
            if (!types.generators.supports(genId)) return Optional.of("chunk generator " + genId);
            var bsId = Identifier.parse(gen.getAsJsonObject("biome_source").get("type").getAsString());
            if (!types.biomes.supports(bsId)) return Optional.of("biome_source " + bsId);
        }
        for (var node : saved.registries().getOrDefault(SETTINGS.key().identifier(), Map.of()).values()) {
            var o = node.json().getAsJsonObject();
            if (o.has("noise_router")) {
                var miss = findMissingDensity(o.get("noise_router"), types);
                if (miss.isPresent()) return miss;
            }
            if (o.has("aquifers")) {
                var miss = findMissingDensity(o.get("aquifers"), types);
                if (miss.isPresent()) return miss;
            }
            if (o.has("material_rule")) {
                var miss = findMissingRule(o.get("material_rule"), types);
                if (miss.isPresent()) return miss;
            }
        }
        for (var node : saved.registries().getOrDefault(DENSITY.key().identifier(), Map.of()).values()) {
            var miss = findMissingDensity(node.json(), types);
            if (miss.isPresent()) return miss;
        }
        for (var node : saved.registries().getOrDefault(CARVER.key().identifier(), Map.of()).values()) {
            var id = Identifier.parse(node.json().getAsJsonObject().get("type").getAsString());
            if (!types.carvers.supports(id)) return Optional.of("carver " + id);
        }
        for (var node : saved.registries().getOrDefault(FEATURE.key().identifier(), Map.of()).values()) {
            var id = Identifier.parse(node.json().getAsJsonObject().get("type").getAsString());
            if (!types.features.supports(id)) return Optional.of("feature " + id);
        }
        for (var node : saved.registries().getOrDefault(PLACED.key().identifier(), Map.of()).values()) {
            for (var el : node.json().getAsJsonObject().getAsJsonArray("placement")) {
                var id = Identifier.parse(el.getAsJsonObject().get("type").getAsString());
                if (!types.modifiers.supports(id)) return Optional.of("placement modifier " + id);
            }
        }
        for (var node : saved.registries().getOrDefault(PROCESSORS.key().identifier(), Map.of()).values()) {
            for (var el : node.json().getAsJsonObject().getAsJsonArray("processors")) {
                var o = el.getAsJsonObject();
                if (o.has("processor_type")) {
                    var id = Identifier.parse(o.get("processor_type").getAsString());
                    if (!types.processors.supports(id)) return Optional.of("structure processor " + id);
                }
            }
        }
        for (var node : saved.registries().getOrDefault(SET.key().identifier(), Map.of()).values()) {
            var id = Identifier.parse(node.json().getAsJsonObject().getAsJsonObject("placement").get("type").getAsString());
            if (!types.placements.supports(id)) return Optional.of("structure placement " + id);
        }
        for (var node : saved.registries().getOrDefault(MATERIAL_RULE.key().identifier(), Map.of()).values()) {
            var miss = findMissingRule(node.json(), types);
            if (miss.isPresent()) return miss;
        }
        for (var node : saved.registries().getOrDefault(MATERIAL_CONDITION.key().identifier(), Map.of()).values()) {
            var miss = findMissingCondition(node.json(), types);
            if (miss.isPresent()) return miss;
        }
        return Optional.empty();
    }

    private static Optional<String> findMissingDensity(JsonElement element, WorldgenTypes<?> types) {
        if (element == null || element.isJsonPrimitive() || element.isJsonNull()) return Optional.empty();
        if (element.isJsonArray()) {
            for (var child : element.getAsJsonArray()) {
                var miss = findMissingDensity(child, types);
                if (miss.isPresent()) return miss;
            }
            return Optional.empty();
        }
        var o = element.getAsJsonObject();
        if (o.has("type") && o.get("type").isJsonPrimitive() && o.get("type").getAsJsonPrimitive().isString()) {
            var id = Identifier.parse(o.get("type").getAsString());
            if (!types.densities.supports(id)) return Optional.of("density function " + id);
        }
        for (var entry : o.entrySet()) {
            if (entry.getKey().equals("type")) continue;
            var miss = findMissingDensity(entry.getValue(), types);
            if (miss.isPresent()) return miss;
        }
        return Optional.empty();
    }

    private static Optional<String> findMissingRule(JsonElement element, WorldgenTypes<?> types) {
        if (element == null || !element.isJsonObject()) return Optional.empty();
        var o = element.getAsJsonObject();
        if (!o.has("type")) return Optional.empty();
        var type = Identifier.parse(o.get("type").getAsString()).toString();
        return switch (type) {
            case "minecraft:sequence" -> {
                for (var child : o.getAsJsonArray("sequence")) {
                    var miss = findMissingRule(child, types);
                    if (miss.isPresent()) yield miss;
                }
                yield Optional.empty();
            }
            case "minecraft:condition" -> {
                var miss = findMissingCondition(o.get("if_true"), types);
                if (miss.isPresent()) yield miss;
                yield findMissingRule(o.get("then_run"), types);
            }
            case "minecraft:ore_vein" -> {
                for (var field : List.of("density", "richness", "filler_gap")) {
                    var miss = findMissingDensity(o.get(field), types);
                    if (miss.isPresent()) yield miss;
                }
                yield Optional.empty();
            }
            default -> Optional.empty();
        };
    }

    private static Optional<String> findMissingCondition(JsonElement element, WorldgenTypes<?> types) {
        if (element == null || !element.isJsonObject()) return Optional.empty();
        var o = element.getAsJsonObject();
        if (!o.has("type")) return Optional.empty();
        var cid = Identifier.parse(o.get("type").getAsString());
        if (!types.conditions.supports(cid)) return Optional.of("material condition " + cid);
        if (cid.toString().equals("minecraft:not") && o.has("invert")) {
            return findMissingCondition(o.get("invert"), types);
        }
        return Optional.empty();
    }

    public Snapshot<S> restore(long seed, WorldgenRandom.Algorithm algorithm, SavedPack saved) throws IOException {
        var files = new LinkedHashMap<Type<?>,Map<Identifier,Document>>();
        var unknown = new HashSet<>(saved.registries.keySet());
        for (var type : TYPES) {
            var id = type.key().identifier();
            unknown.remove(id);
            var documents = new TreeMap<Identifier,Document>(Comparator.comparing(Identifier::toString));
            saved.registries.getOrDefault(id,Map.of()).forEach((key,node) ->
                    documents.put(key,new Document(Path.of("saved-worldgen"),node.json())));
            files.put(type,documents);
        }
        if (!unknown.isEmpty()) throw new IOException("Unknown saved worldgen registries "+unknown);
        var binary = new LinkedHashMap<Identifier,TemplateSource<S>>();
        saved.templates.forEach((id,data) -> binary.put(id,states ->
                TemplateNbt.read(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(data)),states)));
        var snapshot = decode(seed,algorithm,files,binary,id -> {
            var plan = saved.biomeModifiers().get(id);
            return plan == null ? EMPTY_BIOME_PLAN : plan.toPlan();
        }, HighwayResourceManager.worldgenTags(saved.tags));
        applyMaps(snapshot.lookup(),saved.maps,runtimeConditions());
        return snapshot;
    }

    private static HolderLookup.Provider lookup(Map<Type<?>,Map<Identifier,Document>> files, ResourceManager tags) {
        var registries = new ArrayList<Registry<?>>();
        for (var type : TYPES) registries.add(load(type, files.get(type), tags));
        return HolderLookup.Provider.create(registries.toArray(Registry<?>[]::new));
    }

    private Snapshot<S> decode(long seed, WorldgenRandom.Algorithm algorithm,
                               Map<Type<?>,Map<Identifier,Document>> files, Map<Identifier,TemplateSource<S>> binary,
                               Function<Identifier,BiomeEdits.Plan> biomePlans, ResourceManager tags) throws IOException {
        var lookup = lookup(files, tags);
        var stemRegistry = lookup.registryOrThrow(LEVEL_STEM.key());
        var stemIds = List.copyOf(files.get(LEVEL_STEM).keySet());
        var seedOverrides = new LinkedHashMap<Identifier,Snapshot<S>>();
        if (stemIds.size() == 1) {
            var only = stemRegistry.getValueOrThrow(stemIds.getFirst());
            if (only.seedOverride().isPresent()) seed = only.seedOverride().get();
        } else {
            for (var stemId : stemIds) {
                var stem = stemRegistry.getValueOrThrow(stemId);
                if (stem.seedOverride().isPresent() && stem.seedOverride().get() != seed) {
                    var singleFiles = new LinkedHashMap<>(files);
                    singleFiles.put(LEVEL_STEM, Map.of(stemId, files.get(LEVEL_STEM).get(stemId)));
                    seedOverrides.put(stemId, decode(stem.seedOverride().get(), algorithm, singleFiles, binary, biomePlans, tags));
                }
            }
        }
        final long effectiveSeed = seed;
        var noises = sources(lookup,NOISE,files.get(NOISE));
        var functions = sources(lookup,DENSITY,files.get(DENSITY));
        var bindings = new LinkedHashMap<NoiseSettings,DensityLibrary.Snapshot>();
        // Validate unreferenced density functions even when the pack has no terrain settings.
        var shared = !files.get(SETTINGS).isEmpty() ? null
                : new DensityLibrary(densityTypes).reload(effectiveSeed,algorithm,noises,functions);
        var savedRules = new LinkedHashMap<Identifier, JsonElement>();
        files.get(MATERIAL_RULE).forEach((id, doc) -> savedRules.put(id, doc.body()));
        var savedConditions = new LinkedHashMap<Identifier, JsonElement>();
        files.get(MATERIAL_CONDITION).forEach((id, doc) -> savedConditions.put(id, doc.body()));
        var terrain = resolve(lookup,SETTINGS,files.get(SETTINGS),s -> {
            var graph = shared != null ? shared : bindings.computeIfAbsent(s.noise(),noise -> {
                var registry = densityTypes.forRange(new HeightRange(noise.minY(),noise.height()));
                return new DensityLibrary(registry).reload(effectiveSeed,algorithm,noises,functions);
            });
            return terrain(s,graph,files.get(BIOME).keySet(),savedRules,savedConditions);
        });
        // Each Terrain owns its range-bound router. Keep the first graph for the legacy accessor.
        var density = shared != null ? shared : bindings.firstEntry().getValue();
        var availableTemplates = new HashMap<>(templates);
        for (var entry : binary.entrySet()) availableTemplates.put(entry.getKey(),entry.getValue().load(templateStates));
        availableTemplates.putAll(resolve(lookup,TEMPLATE,files.get(TEMPLATE),this::template));
        var processors = resolve(lookup,PROCESSORS,files.get(PROCESSORS),this::compileProcessors);
        var features = resolveFeatures(lookup,files.get(FEATURE),availableTemplates,processors);
        var placed = resolve(lookup,PLACED,files.get(PLACED),p -> new PlacedFeature<>(
                require(features,p.feature()),p.placement().stream().map(this::modifier).toList()));
        var carvers = resolve(lookup,CARVER,files.get(CARVER),this::carver);
        var byBiome = new LinkedHashMap<Identifier,List<WorldCarver>>();
        var biomes = resolve(lookup,BIOME,files.get(BIOME),b -> {
            for (int i = 0; i < b.features().size(); i++)
                checkReferences(placed,b.features().get(i),"$.features["+i+"]");
            checkReferences(carvers,b.carvers(),"$.carvers");
            return b;
        });
        var origins = new LinkedHashSet<String>();
        biomes.replaceAll((id, biome) -> applyEdits(id, biome, biomePlans.apply(id), placed.keySet(), carvers.keySet(), origins));
        var steps = new ArrayList<FeatureSorter.Step<S,Identifier>>();
        biomes.forEach((id,b) -> {
            byBiome.put(id,b.carvers().stream().map(carvers::get).toList());
            for (int i = 0; i < b.features().size(); i++)
                steps.add(new FeatureSorter.Step<>(id,i,b.features().get(i).stream().map(placed::get).toList()));
        });
        var library = new BiomeLibrary<>(biomes,sources(lookup,PARAMETERS,files.get(PARAMETERS)),biomeTypes);
        var dimensions = resolve(lookup,DIMENSION_TYPE,files.get(DIMENSION_TYPE),type -> {
            return type;
        });
        var sets = structures(effectiveSeed,lookup,files,availableTemplates,processors);
        var bound = resolve(lookup,LEVEL_STEM,files.get(LEVEL_STEM),stem -> {
            checkReferences(sets,stem.structureSets(),"$.structure_sets");
            var type = dimensions.get(stem.type());
            if (type==null) throw new IllegalArgumentException("$.type Missing reference "+stem.type());
            var generator = stem.generator();
            var config = terrain.get(generator.settings());
            if (config==null) throw new IllegalArgumentException("$.generator.settings Missing reference "+generator.settings());
            var physical = new HeightRange(type.minY(),type.height());
            var range = config.heights();
            if (!physical.contains(range.minY()) || !physical.contains(range.getMaxY()))
                throw new IllegalArgumentException("$.generator.settings height mismatch "+generator.settings());
            var source = generator.biomeSource().toJson();
            BiomeLibrary.BiomeSource resolved;
            try {
                resolved = library.decode(source);
                resolved.createResolver(config.router().createClimateSampler());
            }
            catch (RuntimeException e) {
                throw new IllegalArgumentException("$.generator.biome_source "+e.getMessage(),e);
            }
            if (generator.type().equals(FlatLevelSource.TYPE)) {
                if (!stem.structureSets().isEmpty()) throw new IllegalArgumentException("Flat terrain has no structures");
                var body = generator.config().orElseThrow().json().getAsJsonObject();
                checkKeys(body,"layers");
                var layers = FlatLevelSource.LAYERS.parse(JsonOps.INSTANCE,body).getOrThrow(IllegalArgumentException::new);
                return Optional.<ChunkGenerator<S,Identifier,NBTTagCompound>>of(
                        new FlatLevelSource<>(type,range,resolved.possibleBiomes(),layers,templateStates));
            }
            if (generator.type().equals(Identifier.parse("minecraft:noise"))) {
                if (generator.config().isPresent()) throw new IllegalArgumentException("Unexpected $.generator.config");
                return Optional.<ChunkGenerator<S,Identifier,NBTTagCompound>>empty();
            }
            var body = generator.config().map(node -> node.json().getAsJsonObject()).orElseGet(JsonObject::new);
            if (body.has("type")) throw new IllegalArgumentException("Unexpected $.generator.config.type");
            body.addProperty("type",generator.type().toString());
            var definition = generatorTypes.parse(JsonOps.INSTANCE,body)
                    .getOrThrow(error -> new IllegalArgumentException("$.generator "+error));
            var custom = Objects.requireNonNull(definition.compile(new WorldgenTypes.Context<>(effectiveSeed,physical,range,resolved,states)));
            if (!physical.equals(custom.getHeightAccessor()) || !range.equals(custom.getHeightAccessorForGeneration())
                    || custom.possibleBiomes().isEmpty() || !resolved.possibleBiomes().containsAll(custom.possibleBiomes()))
                throw new IllegalArgumentException("$.generator invalid height or biome binding");
            return Optional.of(custom);
        });
        var generators = new LinkedHashMap<Identifier,ChunkGenerator<S,Identifier,NBTTagCompound>>();
        bound.forEach((id,result) -> result.ifPresent(generator -> generators.put(id,generator)));
        FeatureSorter<S,Identifier> sorter;
        try { sorter = new FeatureSorter<>(steps); }
        catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(e.getMessage() + " biomes=" + biomes + " modifiers=" + origins, e);
        }
        return new Snapshot<>(lookup,density,library,sorter,terrain,sets,byBiome,generators,blockInfo,seedOverrides);
    }

    static Biome applyEdits(Identifier id, Biome original, BiomeEdits.Plan plan, Set<Identifier> placed,
                            Set<Identifier> carvers, Set<String> origins) {
        if (plan.features().isEmpty() && plan.carvers().isEmpty()) return original;
        var steps = new ArrayList<List<Identifier>>();
        for (var step : original.features()) steps.add(new ArrayList<>(step));
        for (var edit : plan.features()) {
            origins.add(edit.origin());
            if (!edit.add() && edit.step() >= steps.size()) continue;
            while (steps.size() <= edit.step()) steps.add(new ArrayList<>());
            edit(id, steps.get(edit.step()), edit, placed);
        }
        var caves = new ArrayList<>(original.carvers());
        for (var edit : plan.carvers()) edit(id, caves, edit, carvers);
        return new Biome(steps, caves);
    }

    private static void edit(Identifier biome, List<Identifier> values, BiomeEdits.Edit edit, Set<Identifier> known) {
        if (!edit.add()) values.removeIf(edit.id()::equals);
        else {
            if (!known.contains(edit.id())) throw new IllegalArgumentException(edit.origin()
                    + " biome " + biome + " missing reference " + edit.id());
            if (!values.contains(edit.id())) values.add(edit.id());
        }
    }

    private static void checkReferences(Map<Identifier,?> values, List<Identifier> ids, String field) {
        for (int i = 0; i < ids.size(); i++)
            if (!values.containsKey(ids.get(i)))
                throw new IllegalArgumentException(field+"["+i+"] Missing reference "+ids.get(i));
    }

    private static <T> T require(Map<Identifier,T> values, Identifier id) {
        if (!values.containsKey(id)) throw new IllegalArgumentException("Missing reference " + id);
        return values.get(id);
    }

    private static <T> Registry<T> load(Type<T> type, Map<Identifier,Document> paths, ResourceManager tags) {
        var values = new LinkedHashMap<Identifier,T>();
        for (var entry : paths.entrySet()) {
            try {
                var json = entry.getValue().body();
                if (type == DIMENSION_TYPE) checkKeys(json.getAsJsonObject(),"min_y","height","logical_height",
                        "has_skylight","has_ceiling","coordinate_scale","ambient_light","skybox","attributes",
                        "has_fixed_time","timelines","default_clock");
                if (type == LEVEL_STEM) {
                    var stem = json.getAsJsonObject();
                    checkKeys(stem,"type","generator","structure_sets","fish:seed_override");
                    var generator = field(stem,"generator").getAsJsonObject();
                    checkKeys(generator,"type","biome_source","settings","config");
                    var source = field(generator,"biome_source").getAsJsonObject();
                    switch (Identifier.parse(field(source,"type").getAsString()).toString()) {
                        case "minecraft:fixed" -> checkKeys(source,"type","biome");
                        case "minecraft:multi_noise" -> checkKeys(source,"type","preset","biomes");
                        case "minecraft:checkerboard" -> checkKeys(source,"type","biomes","scale");
                        case "minecraft:the_end" -> checkKeys(source,"type");
                        // Custom types validate their fields through the frozen codec during binding.
                    }
                }
                values.put(entry.getKey(),type.codec().parse(JsonOps.INSTANCE,json).getOrThrow(IllegalArgumentException::new));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(entry.getValue().path()+" ["+entry.getKey()+"] "+e.getMessage(),e);
            }
        }
        // Runtime world data owns real tags and data maps. Datagen lookups do not.
        var registry = new MappedRegistry<>(type.key());
        values.forEach((id, value) -> registry.register(ResourceKey.create(type.key(), id), value, RegistrationInfo.BUILT_IN));
        registry.bindAllTagsToEmpty();
        var elements = net.minecraft.tags.TagLoader.ElementLookup.fromWritableRegistry(registry);
        registry.bindTags(net.minecraft.tags.TagLoader.loadTagsForRegistry(tags, registry.key(), elements));
        return registry.freeze();
    }

    private static <T,R> Map<Identifier,R> resolve(HolderLookup.Provider lookup, Type<T> type,
                                                   Map<Identifier,Document> paths, Function<T,R> bind) {
        var values = new LinkedHashMap<Identifier,R>();
        var registry = lookup.registryOrThrow(type.key());
        paths.forEach((id,document) -> {
            try { values.put(id,bind.apply(registry.getValueOrThrow(id))); }
            catch (RuntimeException e) { throw new IllegalArgumentException(document.path()+" ["+id+"] "+e.getMessage(),e); }
        });
        return values;
    }

    private static <T> List<DensityLibrary.Source> sources(HolderLookup.Provider lookup, Type<T> type,
                                                           Map<Identifier,Document> paths) {
        var registry = lookup.registryOrThrow(type.key());
        return paths.entrySet().stream().map(e -> new DensityLibrary.Source(e.getKey(),e.getValue().path().toString(),
                type.codec().encodeStart(JsonOps.INSTANCE,registry.getValueOrThrow(e.getKey())).getOrThrow())).toList();
    }

    private Terrain<S> terrain(Settings s, DensityLibrary.Snapshot d, Set<Identifier> biomes,
                               Map<Identifier, JsonElement> savedRules, Map<Identifier, JsonElement> savedConditions) {
        var heights = new HeightRange(s.noise().minY(),s.noise().height());
        var fluid = s.defaultFluid().map(n -> terrainState(n.toJson(),"default_fluid"));
        var materials = s.materialRule().map(n -> rule(n.toJson(),d,heights,biomes,savedRules,savedConditions,new LinkedHashSet<>(),new LinkedHashSet<>(),0))
                .orElse(c -> null);
        Function<Aquifer.FluidPicker,Aquifer> factory = Aquifer::createDisabled;
        if (s.aquifers().isPresent()) {
            var o = s.aquifers().get().toJson().getAsJsonObject();
            var config = new Aquifer.Config(d.decode(field(o,"surface_level")),d.decode(field(o,"barrier")),
                    d.decode(field(o,"fluid_level_floodedness")),d.decode(field(o,"fluid_level_spread")),
                    d.decode(field(o,"lava")),d.decode(field(o,"exclusion")));
            var random = d.randomState().getOrCreateRandomFactory(Identifier.parse("minecraft:aquifer"));
            factory = picker -> new Aquifer.NoiseBasedAquifer(config,picker,random);
        }
        var router = d.router(s.router().toJson().getAsJsonObject());
        var rs = d.randomState();
        var surfaceId = Identifier.parse("minecraft:surface");
        var secondaryId = Identifier.parse("minecraft:surface_secondary");
        var surfaceNoise = rs.hasNoise(surfaceId) ? rs.noise(surfaceId)
                : new net.minecraft.world.level.levelgen.synth.NormalNoise(-6, 3, 1.0,
                        net.minecraft.world.level.levelgen.synth.NormalNoise.Normalization.ENABLED, List.of(1.0, 1.0, 1.0))
                        .create(rs.getOrCreateRandomFactory(surfaceId).fromHashOf("minecraft:surface"));
        var secondaryNoise = rs.hasNoise(secondaryId) ? rs.noise(secondaryId)
                : new net.minecraft.world.level.levelgen.synth.NormalNoise(-6, 6, 1.0,
                        net.minecraft.world.level.levelgen.synth.NormalNoise.Normalization.ENABLED, List.of(1.0, 1.0, 0.0, 1.0, 1.0, 1.0))
                        .create(rs.getOrCreateRandomFactory(secondaryId).fromHashOf("minecraft:surface_secondary"));
        var surfaceRandom = rs.getOrCreateRandomFactory(surfaceId);
        var surfaceCtx = new ChunkTerrainBuilder.SurfaceContext() {
            @Override public int surfaceDepth(int x, int z) {
                double n = surfaceNoise.get(x, 0.0, z);
                return (int) (n * 2.75 + 3.0 + surfaceRandom.at(x, 0, z).nextDouble() * 0.25);
            }
            @Override public double surfaceSecondary(int x, int z) {
                return secondaryNoise.get(x, 0.0, z);
            }
            @Override public int preliminarySurface(int x, int z) {
                return (int) Math.floor(router.chunkSurfaceLevel().sampleValue(x & ~3, 0, z & ~3));
            }
        };
        return new Terrain<>(s,router,heights,fluid,materials,factory,surfaceCtx);
    }

    private S terrainState(JsonElement json, String key) {
        if (json.isJsonObject()) {
            var o = json.getAsJsonObject();
            checkKeys(o, "Name", "Properties");
            var id = Identifier.parse(string(field(o, "Name"), key + ".Name"));
            if (o.has("Properties")) {
                var propsJson = o.get("Properties");
                if (!propsJson.isJsonObject())
                    throw new IllegalArgumentException("Expected object for " + key + ".Properties");
                var props = new TreeMap<String, String>();
                for (var entry : propsJson.getAsJsonObject().entrySet()) {
                    if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString())
                        throw new IllegalArgumentException("Expected string for " + key + ".Properties." + entry.getKey());
                    props.put(entry.getKey(), entry.getValue().getAsString());
                }
                return Objects.requireNonNull(templateStates.apply(id, props), "Missing " + key + " state " + id);
            }
            return Objects.requireNonNull(states.apply(id), "Missing " + key + " state " + id);
        }
        var id = Identifier.parse(string(json, key));
        return Objects.requireNonNull(states.apply(id), "Missing " + key + " state " + id);
    }

    private MaterialRules.Rule<S> rule(JsonElement json, DensityLibrary.Snapshot d, HeightRange heights,
                                       Set<Identifier> biomes, Map<Identifier, JsonElement> savedRules,
                                       Map<Identifier, JsonElement> savedConditions, Set<Identifier> ruleStack,
                                       Set<Identifier> condStack, int depth) {
        if (depth > 64) throw new IllegalArgumentException("Material rule nesting exceeds 64");
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            var id = Identifier.parse(json.getAsString());
            var target = savedRules.get(id);
            if (target == null) throw new IllegalArgumentException("Missing material_rule " + id);
            if (!ruleStack.add(id)) throw new IllegalArgumentException("Material rule cycle " + id);
            try {
                return rule(target, d, heights, biomes, savedRules, savedConditions, ruleStack, condStack, depth + 1);
            } finally {
                ruleStack.remove(id);
            }
        }
        var o = json.getAsJsonObject();
        var type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:block" -> MaterialRules.block(terrainState(field(o,"result_state"),"result_state"));
            case "minecraft:sequence" -> {
                var rules = new ArrayList<MaterialRules.Rule<S>>();
                for (var child : array(o,"sequence"))
                    rules.add(rule(child,d,heights,biomes,savedRules,savedConditions,ruleStack,condStack,depth+1));
                yield MaterialRules.sequence(rules);
            }
            case "minecraft:condition" -> MaterialRules.condition(
                    condition(field(o,"if_true"),d,heights,biomes,savedConditions,condStack,depth+1),
                    rule(field(o,"then_run"),d,heights,biomes,savedRules,savedConditions,ruleStack,condStack,depth+1));
            case "minecraft:bandlands" -> {
                var bands = new ArrayList<S>();
                for (var el : array(o,"bands")) bands.add(terrainState(el,"bands"));
                net.minecraft.world.level.levelgen.densityfunction.DensitySampler offset = o.has("offset") ? d.decode(o.get("offset")) : (x, y, z) -> 0f;
                yield MaterialRules.bandlands(bands, offset);
            }
            case "minecraft:ore_vein" -> {
                float chance = value(o,"raw_ore_chance");
                if (chance < 0 || chance > 1) throw new IllegalArgumentException("Invalid raw_ore_chance");
                yield new OreVeinRule<>(terrainState(field(o,"ore_block"),"ore_block"),
                        terrainState(field(o,"raw_ore_block"),"raw_ore_block"),
                        terrainState(field(o,"filler_block"),"filler_block"),chance,
                        d.decode(field(o,"density")),d.decode(field(o,"richness")),d.decode(field(o,"filler_gap")),
                        d.randomState().getOrCreateRandomFactory(Identifier.parse("minecraft:ore")));
            }
            default -> throw new IllegalArgumentException("Unknown material_rule "+type);
        };
    }

    private Predicate<MaterialRules.Context> condition(JsonElement json, DensityLibrary.Snapshot d,
                                                       HeightRange heights, Set<Identifier> biomes,
                                                       Map<Identifier, JsonElement> savedConditions,
                                                       Set<Identifier> condStack, int depth) {
        if (depth > 64) throw new IllegalArgumentException("Material condition nesting exceeds 64");
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            var id = Identifier.parse(json.getAsString());
            var target = savedConditions.get(id);
            if (target == null) throw new IllegalArgumentException("Missing material_condition " + id);
            if (!condStack.add(id)) throw new IllegalArgumentException("Material condition cycle " + id);
            try {
                return condition(target, d, heights, biomes, savedConditions, condStack, depth + 1);
            } finally {
                condStack.remove(id);
            }
        }
        var o = json.getAsJsonObject();
        var type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:vertical_gradient" -> MaterialRules.verticalGradient(
                    d.randomState().getOrCreateRandomFactory(Identifier.parse(string(field(o,"random_name"),"random_name"))),
                    anchor(o,"true_at_and_below").resolveY(heights),anchor(o,"false_at_and_above").resolveY(heights));
            case "minecraft:biome" -> {
                var ids = new HashSet<Identifier>();
                for (var entry : array(o,"biome_is")) {
                    var id = Identifier.parse(string(entry,"biome_is"));
                    if (!biomes.contains(id)) throw new IllegalArgumentException("Missing biome "+id);
                    ids.add(id);
                }
                yield c -> ids.contains(c.biome());
            }
            case "minecraft:steep" -> MaterialRules.Context::steep;
            case "fish:dry" -> MaterialRules.Context::dry;
            case "minecraft:hole" -> MaterialRules.Context::hole;
            case "minecraft:above_preliminary_surface" -> MaterialRules.Context::abovePreliminarySurface;
            case "minecraft:not" -> condition(field(o,"invert"),d,heights,biomes,savedConditions,condStack,depth+1).negate();
            case "minecraft:y_above" -> {
                int targetY = anchor(o,"anchor").resolveY(heights);
                int mult = integer(o,"surface_depth_multiplier");
                boolean addStone = o.get("add_stone_depth").getAsBoolean();
                yield c -> c.y() + (addStone ? c.stoneAbove() : 0) >= targetY + c.surfaceDepth() * mult;
            }
            case "minecraft:water" -> {
                int offset = integer(o,"offset");
                int mult = integer(o,"surface_depth_multiplier");
                boolean addStone = o.get("add_stone_depth").getAsBoolean();
                yield c -> c.waterHeight() == Integer.MIN_VALUE
                        || c.y() + (addStone ? c.stoneAbove() : 0) >= c.waterHeight() + offset + c.surfaceDepth() * mult;
            }
            case "minecraft:stone_depth" -> {
                int offset = integer(o,"offset");
                boolean addSurface = o.get("add_surface_depth").getAsBoolean();
                int secondaryRange = integer(o,"secondary_depth_range");
                String surfaceType = string(field(o,"surface_type"),"surface_type");
                boolean ceiling = switch (surfaceType) {
                    case "floor" -> false;
                    case "ceiling" -> true;
                    default -> throw new IllegalArgumentException("Invalid surface_type " + surfaceType);
                };
                yield c -> {
                    int stone = ceiling ? c.stoneBelow() : c.stoneAbove();
                    int sd = addSurface ? c.surfaceDepth() : 0;
                    double secVal = Math.max(-1.0, Math.min(1.0, c.surfaceSecondary()));
                    int sec = secondaryRange == 0 ? 0 : (int) ((secVal + 1.0) * 0.5 * secondaryRange);
                    return stone <= 1 + offset + sd + sec;
                };
            }
            case "minecraft:noise_threshold" -> {
                var noise = d.randomState().noise(Identifier.parse(string(field(o,"noise"),"noise")));
                double min = number(o,"min_threshold");
                double max = number(o,"max_threshold");
                boolean is3d = o.has("is_3d") && o.get("is_3d").getAsBoolean();
                yield c -> {
                    double v = noise.get(c.x(), is3d ? c.y() : 0.0, c.z());
                    return v >= min && v <= max;
                };
            }
            default -> Objects.requireNonNull(conditions.parse(JsonOps.INSTANCE,o)
                    .getOrThrow(error -> new IllegalArgumentException("if_true "+type+": "+error)).compile(),
                    "Missing evaluator for "+type);
        };
    }

    private S state(JsonObject o, String key) {
        var id = Identifier.parse(string(field(o,key),key));
        return Objects.requireNonNull(states.apply(id),"Missing state "+id);
    }

    private BlockStateProvider<S> provider(JsonObject o, String key) {
        return provider(field(o,key),0);
    }

    private BlockStateProvider<S> provider(JsonElement json, int depth) {
        if (depth > 32) throw new IllegalArgumentException("Provider nesting exceeds 32");
        if (json.isJsonArray()) return weighted(json.getAsJsonArray(),"state");
        if (!json.isJsonObject() || !json.getAsJsonObject().has("type"))
            return BlockStateProvider.simple(terrainState(json,"state"));
        var o = json.getAsJsonObject();
        var type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:simple", "minecraft:simple_state_provider" ->
                    BlockStateProvider.simple(terrainState(field(o,"state"),"state"));
            case "minecraft:weighted", "minecraft:weighted_state_provider" ->
                    weighted(array(o,"entries"),"data");
            case "minecraft:rule_based", "minecraft:rule_based_state_provider" -> {
                var rules = new ArrayList<RuleBasedStateProvider.Rule<S>>();
                for (var element : array(o,"rules")) {
                    var rule = element.getAsJsonObject();
                    rules.add(new RuleBasedStateProvider.Rule<>(matching(rule,"if_true"),
                            provider(field(rule,"then"),depth+1)));
                }
                yield new RuleBasedStateProvider<>(o.has("fallback") ? provider(field(o,"fallback"),depth+1) : null,rules);
            }
            case "minecraft:noise_provider" -> {
                long nseed = field(o,"seed").getAsLong();
                var noiseDef = net.minecraft.world.level.levelgen.synth.NormalNoise.CODEC
                        .parse(JsonOps.INSTANCE, field(o,"noise")).getOrThrow(IllegalArgumentException::new);
                float scale = value(o,"scale");
                var list = new ArrayList<S>();
                for (var el : array(o,"states")) list.add(terrainState(el,"states"));
                yield BlockStateProvider.noiseProvider(noiseDef.create(new WorldgenRandom(new LegacyRandomSource(nseed))), scale, list);
            }
            case "minecraft:noise_threshold_provider" -> {
                long nseed = field(o,"seed").getAsLong();
                var noiseDef = net.minecraft.world.level.levelgen.synth.NormalNoise.CODEC
                        .parse(JsonOps.INSTANCE, field(o,"noise")).getOrThrow(IllegalArgumentException::new);
                float scale = value(o,"scale");
                float threshold = value(o,"threshold");
                float highChance = value(o,"high_chance");
                S defaultState = terrainState(field(o,"default_state"),"default_state");
                var lows = new ArrayList<S>();
                for (var el : array(o,"low_states")) lows.add(terrainState(el,"low_states"));
                var highs = new ArrayList<S>();
                for (var el : array(o,"high_states")) highs.add(terrainState(el,"high_states"));
                yield BlockStateProvider.noiseThresholdProvider(
                        noiseDef.create(new WorldgenRandom(new LegacyRandomSource(nseed))),
                        scale, threshold, highChance, defaultState, lows, highs);
            }
            default -> throw new IllegalArgumentException("Unsupported state provider "+type);
        };
    }

    private BlockStateProvider<S> weighted(JsonArray list, String key) {
        if (list.isEmpty()) throw new IllegalArgumentException("Empty weighted provider");
        var entries = new ArrayList<BlockStateProvider.Entry<S>>();
        for (var element : list) {
            var entry = element.getAsJsonObject();
            entries.add(new BlockStateProvider.Entry<>(terrainState(field(entry,key),key),integer(entry,"weight")));
        }
        return BlockStateProvider.weighted(entries);
    }

    private BlockPredicate<S> matching(JsonObject o, String key) {
        return predicate(field(o,key),0);
    }

    private BlockPredicate<S> predicate(JsonElement json, int depth) {
        if (depth > 32) throw new IllegalArgumentException("Predicate nesting exceeds 32");
        if (!json.isJsonObject()) return BlockPredicate.matching(terrainState(json,"blocks")::equals);
        var o = json.getAsJsonObject();
        var type = Identifier.parse(string(field(o,"type"),"type")).toString();
        BlockPredicate<S> result = switch (type) {
            case "minecraft:true" -> (w,p) -> true;
            case "minecraft:inside_world_bounds" -> (w,p) -> w.heights().contains(p.y());
            case "minecraft:height_range" -> {
                var min = anchor(o,"min_inclusive");
                var max = anchor(o,"max_inclusive");
                yield (w,p) -> p.y() >= min.resolveY(w.heights()) && p.y() <= max.resolveY(w.heights());
            }
            case "minecraft:matching_blocks" -> {
                var blocks = field(o,"blocks");
                var allowed = new HashSet<S>();
                if (blocks.isJsonArray()) for (var block : blocks.getAsJsonArray()) allowed.add(terrainState(block,"blocks"));
                else allowed.add(terrainState(blocks,"blocks"));
                yield BlockPredicate.matching(allowed::contains);
            }
            case "minecraft:matching_block_tag" -> {
                String raw = string(field(o,"tag"),"tag");
                var tagId = Identifier.parse(raw.startsWith("#") ? raw.substring(1) : raw);
                yield BlockPredicate.matchingTag(tagId);
            }
            case "minecraft:matching_fluids" -> {
                var fluids = field(o,"fluids");
                var allowed = new HashSet<S>();
                if (fluids.isJsonArray()) for (var f : fluids.getAsJsonArray()) allowed.add(terrainState(f,"fluids"));
                else allowed.add(terrainState(fluids,"fluids"));
                yield BlockPredicate.matchingFluids(allowed);
            }
            case "minecraft:solid" -> BlockPredicate.solid();
            case "minecraft:replaceable" -> BlockPredicate.replaceable();
            case "minecraft:below_heightmap" ->
                    BlockPredicate.belowHeightmap(Heightmap.Types.fromName(string(field(o,"heightmap"),"heightmap")));
            case "minecraft:has_sturdy_face" -> BlockPredicate.hasSturdyFace();
            case "minecraft:not" -> predicate(field(o,"predicate"),depth+1).not();
            case "minecraft:all_of", "minecraft:any_of" -> {
                boolean all = type.equals("minecraft:all_of");
                var children = new ArrayList<BlockPredicate<S>>();
                for (var child : array(o,"predicates")) children.add(predicate(child,depth+1));
                yield (w,p) -> {
                    for (var child : children) if (child.test(w,p) != all) return !all;
                    return all;
                };
            }
            default -> throw new IllegalArgumentException("Unsupported block predicate "+type);
        };
        if (!o.has("offset")) return result;
        var offset = array(o,"offset");
        if (offset.size() != 3) throw new IllegalArgumentException("Expected three offset coordinates");
        int[] delta = new int[3];
        for (int i=0;i<3;i++) {
            delta[i] = integer(offset.get(i),"offset");
            if (delta[i] < -16 || delta[i] > 16) throw new IllegalArgumentException("Offset outside [-16,16]");
        }
        return result.offset(delta[0],delta[1],delta[2]);
    }

    private Map<Identifier,Feature<S>> resolveFeatures(HolderLookup.Provider lookup,
                                                       Map<Identifier,Document> docs,
                                                       Map<Identifier,StructureTemplate<S>> availableTemplates,
                                                       Map<Identifier,List<StructureTemplate.Processor<S>>> processors) {
        var resolved = new LinkedHashMap<Identifier,Feature<S>>();
        var raw = new LinkedHashMap<Identifier,JsonElement>();
        docs.forEach((id, doc) -> raw.put(id, doc.body()));
        var stack = new LinkedHashSet<Identifier>();
        docs.forEach((id, doc) -> {
            if (resolved.containsKey(id)) return;
            try {
                stack.add(id);
                try {
                    resolved.put(id, featureNode(raw.get(id), raw, resolved, stack, availableTemplates, processors, 0));
                } finally {
                    stack.remove(id);
                }
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(doc.path() + " [" + id + "] " + e.getMessage(), e);
            }
        });
        return resolved;
    }

    private Feature<S> featureNode(JsonElement json, Map<Identifier,JsonElement> raw,
                                   Map<Identifier,Feature<S>> resolved, Set<Identifier> stack,
                                   Map<Identifier,StructureTemplate<S>> availableTemplates,
                                   Map<Identifier,List<StructureTemplate.Processor<S>>> processors, int depth) {
        if (depth > 64) throw new IllegalArgumentException("Feature nesting exceeds 64");
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            var id = Identifier.parse(json.getAsString());
            if (resolved.containsKey(id)) return resolved.get(id);
            var target = raw.get(id);
            if (target == null) throw new IllegalArgumentException("Missing feature reference " + id);
            if (!stack.add(id)) throw new IllegalArgumentException("Feature cycle " + id);
            try {
                var built = featureNode(target, raw, resolved, stack, availableTemplates, processors, depth + 1);
                resolved.put(id, built);
                return built;
            } finally {
                stack.remove(id);
            }
        }
        var o = json.getAsJsonObject();
        String type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:no_op" -> (r, rnd, p) -> true;
            case "minecraft:simple_block" -> Feature.simpleBlock(provider(o,"state"));
            case "minecraft:replace_single_block" -> Feature.replace(matching(o,"target"),provider(o,"state"));
            case "minecraft:ore" -> new OreFeature<>(matching(o,"target"),terrainState(field(o,"state"),"state"),integer(o,"size"),
                    o.has("discard_chance_on_air_exposure") ? value(o,"discard_chance_on_air_exposure") : 0,
                    matching(o,"air"));
            case "minecraft:scattered_ore" -> new ScatteredOreFeature<>(matching(o,"target"),
                    terrainState(field(o,"state"),"state"), integer(o,"size"),
                    o.has("discard_chance_on_air_exposure") ? value(o,"discard_chance_on_air_exposure") : 0,
                    o.has("air") ? matching(o,"air") : null);
            case "minecraft:disk" -> {
                var rad = field(o,"radius");
                int minR, maxR;
                if (rad.isJsonPrimitive()) {
                    minR = maxR = integer(rad,"radius");
                } else if (rad.isJsonArray()) {
                    var arr = rad.getAsJsonArray();
                    minR = integer(arr.get(0),"radius[0]");
                    maxR = integer(arr.get(1),"radius[1]");
                } else {
                    var ro = rad.getAsJsonObject();
                    minR = integer(ro,"min_inclusive");
                    maxR = integer(ro,"max_inclusive");
                }
                yield new DiskFeature<>(provider(o,"state_provider"), matching(o,"target"),
                        minR, maxR, integer(o,"half_height"));
            }
            case "minecraft:block_column" -> {
                var layers = new ArrayList<BlockColumnFeature.Layer<S>>();
                for (var el : array(o,"layers")) {
                    var lo = el.getAsJsonObject();
                    layers.add(new BlockColumnFeature.Layer<>(integer(lo,"height"), provider(lo,"provider")));
                }
                int dir = switch (string(field(o,"direction"),"direction")) {
                    case "up" -> 1;
                    case "down" -> -1;
                    default -> throw new IllegalArgumentException("Invalid block_column direction");
                };
                boolean prio = o.has("prioritize_tip") && o.get("prioritize_tip").getAsBoolean();
                yield new BlockColumnFeature<>(layers, dir, matching(o,"allowed_placement"), prio);
            }
            case "minecraft:block_blob" -> new BlockBlobFeature<>(terrainState(field(o,"state"),"state"),
                    o.has("ground") ? matching(o,"ground") : null);
            case "minecraft:geode" -> {
                var innerPlacements = new ArrayList<S>();
                if (o.has("inner_placements")) {
                    for (var el : array(o,"inner_placements")) innerPlacements.add(terrainState(el,"inner_placements"));
                }
                yield new GeodeFeature<>(
                        provider(o,"filling_provider"), provider(o,"inner_layer_provider"),
                        provider(o,"alternate_inner_layer_provider"), provider(o,"middle_layer_provider"),
                        provider(o,"outer_layer_provider"), innerPlacements,
                        o.has("cannot_replace") ? matching(o,"cannot_replace") : null,
                        o.has("crack_chance") ? number(o,"crack_chance") : 0.95,
                        o.has("outer_wall_distance") ? integer(o,"outer_wall_distance") : 5,
                        o.has("distribution_points") ? integer(o,"distribution_points") : 4,
                        o.has("point_offset") ? integer(o,"point_offset") : 1);
            }
            case "minecraft:spring_feature" -> new SpringFeature<>(terrainState(field(o,"state"),"state"),
                    !o.has("requires_block_below") || o.get("requires_block_below").getAsBoolean(),
                    o.has("rock_count") ? integer(o,"rock_count") : 4,
                    o.has("hole_count") ? integer(o,"hole_count") : 1,
                    matching(o,"valid_blocks"));
            case "minecraft:lake" -> {
                S airState = null;
                try { airState = states.apply(Identifier.parse("minecraft:air")); } catch (RuntimeException ignored) {}
                yield new LakeFeature<>(provider(o,"fluid"),
                        o.has("barrier") ? provider(o,"barrier") : null, airState);
            }
            case "minecraft:vegetation_patch" -> {
                int dir = switch (string(field(o,"surface"),"surface")) {
                    case "floor" -> -1;
                    case "ceiling" -> 1;
                    default -> throw new IllegalArgumentException("Invalid vegetation_patch surface");
                };
                var veg = featureNode(field(o,"vegetation_feature"), raw, resolved, stack, availableTemplates, processors, depth + 1);
                yield new VegetationPatchFeature<>(dir, matching(o,"replaceable"), provider(o,"ground_state"), veg,
                        integer(o,"depth"),
                        o.has("extra_bottom_block_chance") ? value(o,"extra_bottom_block_chance") : 0f,
                        integer(o,"vertical_range"),
                        o.has("vegetation_chance") ? value(o,"vegetation_chance") : 0.5f,
                        integer(o,"xz_radius"),
                        o.has("extra_edge_column_chance") ? value(o,"extra_edge_column_chance") : 0.3f);
            }
            case "minecraft:template" -> {
                var tplId = Identifier.parse(string(field(o,"template"),"template"));
                var tpl = require(availableTemplates, tplId);
                var procList = o.has("processors")
                        ? require(processors, Identifier.parse(string(o.get("processors"),"processors")))
                        : List.<StructureTemplate.Processor<S>>of();
                int rot = -1;
                if (o.has("rotation")) {
                    rot = switch (string(o.get("rotation"),"rotation")) {
                        case "random" -> -1;
                        case "none" -> 0;
                        case "clockwise_90" -> 1;
                        case "180" -> 2;
                        case "counterclockwise_90" -> 3;
                        default -> throw new IllegalArgumentException("Invalid template rotation");
                    };
                }
                yield new TemplateFeature<>(tpl, procList, rot);
            }
            case "minecraft:sequence" -> {
                var list = new ArrayList<Feature<S>>();
                for (var el : array(o,"features"))
                    list.add(featureNode(el, raw, resolved, stack, availableTemplates, processors, depth + 1));
                yield Feature.sequence(list);
            }
            case "minecraft:simple_random_selector" -> {
                var list = new ArrayList<Feature<S>>();
                for (var el : array(o,"features"))
                    list.add(featureNode(el, raw, resolved, stack, availableTemplates, processors, depth + 1));
                yield Feature.randomSelector(list);
            }
            case "minecraft:random_selector" -> {
                var entries = new ArrayList<Map.Entry<Float, Feature<S>>>();
                for (var el : array(o,"features")) {
                    var eo = el.getAsJsonObject();
                    float chance = value(eo,"chance");
                    var feat = featureNode(field(eo,"feature"), raw, resolved, stack, availableTemplates, processors, depth + 1);
                    entries.add(Map.entry(chance, feat));
                }
                var fallback = featureNode(field(o,"default"), raw, resolved, stack, availableTemplates, processors, depth + 1);
                yield (region, rnd, origin) -> {
                    for (var e : entries) {
                        if (rnd.nextFloat() < e.getKey()) return e.getValue().place(region, rnd, origin);
                    }
                    return fallback.place(region, rnd, origin);
                };
            }
            case "minecraft:weighted_random_selector" -> {
                var entries = new ArrayList<Map.Entry<Integer, Feature<S>>>();
                int total = 0;
                for (var el : array(o,"entries")) {
                    var eo = el.getAsJsonObject();
                    int w = integer(eo,"weight");
                    if (w <= 0) throw new IllegalArgumentException("Invalid feature weight");
                    total = Math.addExact(total, w);
                    entries.add(Map.entry(w, featureNode(field(eo,"data"), raw, resolved, stack, availableTemplates, processors, depth + 1)));
                }
                if (entries.isEmpty()) throw new IllegalArgumentException("Empty weighted_random_selector");
                int sum = total;
                yield (region, rnd, origin) -> {
                    int pick = rnd.nextInt(sum);
                    for (var e : entries) if ((pick -= e.getKey()) < 0) return e.getValue().place(region, rnd, origin);
                    throw new AssertionError();
                };
            }
            case "minecraft:tree" -> tree(o);
            default -> Objects.requireNonNull(featureTypes.parse(JsonOps.INSTANCE,o)
                    .getOrThrow(error -> new IllegalArgumentException(type+": "+error))
                    .compile(id -> Objects.requireNonNull(states.apply(id),"Missing feature state "+id)),
                    "Missing feature implementation "+type);
        };
    }

    private static JsonObject component(JsonObject tree, String key, String expected) {
        var o = field(tree,key).getAsJsonObject();
        if (!Identifier.parse(string(field(o,"type"),"type")).toString().equals(expected))
            throw new IllegalArgumentException("Unsupported "+key+" "+o.get("type"));
        return o;
    }

    private TreeFeature<S> tree(JsonObject o) {
        int min, extra, second = 0, radius, height = 2;
        if (o.has("trunk_placer")) {
            var trunk = component(o,"trunk_placer","minecraft:straight_trunk_placer");
            min = integer(trunk,"base_height");
            extra = integer(trunk,"height_rand_a");
            second = integer(trunk,"height_rand_b");
        } else {
            min = integer(o,"min_height");
            extra = integer(o,"extra_height");
        }
        if (o.has("foliage_placer")) {
            var crown = component(o,"foliage_placer","fish:rounded");
            radius = integer(crown,"radius");
            height = integer(crown,"height");
        } else radius = integer(o,"radius");
        var decorators = new ArrayList<Feature<S>>();
        if (o.has("decorators")) for (var element : array(o,"decorators")) {
            var d = element.getAsJsonObject();
            if (!Identifier.parse(string(field(d,"type"),"type")).toString().equals("fish:offset_block"))
                throw new IllegalArgumentException("Unsupported tree decorator "+d.get("type"));
            var delta = pos(d);
            if (Math.max(Math.abs((long)delta.x()),Math.abs((long)delta.z())) > 16 || Math.abs((long)delta.y()) > 4096)
                throw new IllegalArgumentException("Decorator offset outside tree limits");
            var place = Feature.replace(matching(d,"predicate"),provider(d,"state"));
            decorators.add((region,r,p) -> place.place(region,r,p.offset(delta.x(),delta.y(),delta.z())));
        }
        return new TreeFeature<>(min,extra,radius,matching(o,"ground"),matching(o,"replaceable"),
                provider(o,o.has("trunk_provider") ? "trunk_provider" : "trunk"),
                provider(o,o.has("foliage_provider") ? "foliage_provider" : "foliage"),
                o.has("roots") ? provider(o,"roots") : null,decorators,second,height);
    }

    private static VerticalAnchor anchor(JsonObject o, String key) {
        return VerticalAnchor.CODEC.parse(JsonOps.INSTANCE,field(o,key)).getOrThrow(IllegalArgumentException::new);
    }

    private WorldCarver carver(CarverData data) {
        var o = data.toJson().getAsJsonObject();
        var type = Identifier.parse(string(field(o,"type"),"type")).toString();
        if (!type.equals("minecraft:cave") && !type.equals("minecraft:canyon"))
            return Objects.requireNonNull(carverTypes.parse(JsonOps.INSTANCE,o)
                    .getOrThrow(IllegalArgumentException::new).compile(),"Missing carver");
        float probability = value(o,"probability");
        var y = height(field(o,"y").getAsJsonObject());
        return switch (type) {
            case "minecraft:cave" -> {
                checkKeys(o,"type","probability","y","count","vertical_radius_multiplier","floor_level");
                int count = integer(o,"count");
                if (count < 0 || count > 256) throw new IllegalArgumentException("Invalid cave count");
                yield new CaveWorldCarver(probability,y,count,
                        value(o,"vertical_radius_multiplier"),value(o,"floor_level"));
            }
            case "minecraft:canyon" -> {
                checkKeys(o,"type","probability","y","shape");
                var shape = field(o,"shape").getAsJsonObject();
                checkKeys(shape,"thickness","y_scale","distance_factor","width_smoothness");
                float distance = value(shape,"distance_factor");
                if (distance <= 0 || distance > 1) throw new IllegalArgumentException("Invalid canyon distance_factor");
                yield new CanyonWorldCarver(probability,y,value(shape,"thickness"),value(shape,"y_scale"),
                        Math.max(1,Math.round(112*distance)),integer(shape,"width_smoothness"));
            }
            default -> throw new IllegalArgumentException("Unsupported carver "+type);
        };
    }

    private static void checkKeys(JsonObject o, String... keys) {
        var allowed = Set.of(keys);
        for (String key : o.keySet()) if (!allowed.contains(key))
            throw new IllegalArgumentException("Unsupported field "+key);
    }

    private static HeightProvider height(JsonObject o) {
        if (!o.has("type")) return HeightProvider.constant(VerticalAnchor.CODEC.parse(JsonOps.INSTANCE,o).getOrThrow());
        String type = Identifier.parse(string(field(o,"type"),"type")).toString();
        if (type.equals("minecraft:weighted_list")) {
            var entries = new ArrayList<HeightProvider.Weighted>();
            for (var el : array(o,"distribution")) {
                var eo = el.getAsJsonObject();
                entries.add(new HeightProvider.Weighted(integer(eo,"weight"), height(field(eo,"data").getAsJsonObject())));
            }
            return HeightProvider.weightedList(entries);
        }
        var min = anchor(o,"min_inclusive");
        var max = anchor(o,"max_inclusive");
        return switch (type) {
            case "minecraft:uniform" -> HeightProvider.uniform(min,max);
            case "minecraft:trapezoid" -> HeightProvider.trapezoid(min,max,o.has("plateau") ? integer(o,"plateau") : 0);
            case "minecraft:biased_to_bottom", "minecraft:very_biased_to_bottom" ->
                    HeightProvider.biasedToBottom(min,max,o.has("inner") ? integer(o,"inner") : 1,
                            type.equals("minecraft:very_biased_to_bottom"));
            default -> throw new IllegalArgumentException("Unsupported height provider " + type);
        };
    }

    private PlacementModifier<S> modifier(PlacementModifierData data) {
        var o = data.toJson().getAsJsonObject();
        String type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:height_range" -> PlacementModifier.heightRange(height(field(o,"height").getAsJsonObject()));
            case "minecraft:block_predicate_filter" -> PlacementModifier.filter(matching(o,o.has("predicate") ? "predicate" : "state"));
            case "minecraft:random_chance" -> PlacementModifier.randomChance(value(o,"chance"));
            case "minecraft:count" -> PlacementModifier.count(integer(o,"count"));
            case "minecraft:in_square" -> PlacementModifier.inSquare();
            case "minecraft:rarity_filter" -> PlacementModifier.rarity(integer(o,"chance"));
            case "fish:offset" -> PlacementModifier.offset(integer(o,"x"),integer(o,"y"),integer(o,"z"));
            case "minecraft:offset" -> o.has("xz_spread") || o.has("y_spread")
                    ? PlacementModifier.offsetSpread(o.has("xz_spread") ? integer(o,"xz_spread") : 0,
                            o.has("y_spread") ? integer(o,"y_spread") : 0)
                    : PlacementModifier.offset(integer(o,"x"),integer(o,"y"),integer(o,"z"));
            case "minecraft:biome" -> PlacementModifier.biome();
            case "minecraft:heightmap" ->
                    PlacementModifier.heightmap(Heightmap.Types.fromName(string(field(o,"heightmap"),"heightmap")));
            case "minecraft:environment_scan" -> {
                int dir = switch (string(field(o,"direction_of_search"),"direction_of_search")) {
                    case "up" -> 1;
                    case "down" -> -1;
                    default -> throw new IllegalArgumentException("Invalid direction_of_search");
                };
                var target = matching(o,"target_condition");
                var allowed = o.has("allowed_search_condition") ? matching(o,"allowed_search_condition")
                        : (BlockPredicate<S>) (w, p) -> true;
                yield PlacementModifier.environmentScan(dir, target, allowed, integer(o,"max_steps"));
            }
            case "minecraft:surface_water_depth_filter" ->
                    PlacementModifier.surfaceWaterDepthFilter(integer(o,"max_water_depth"));
            case "minecraft:surface_relative_threshold_filter" ->
                    PlacementModifier.surfaceRelativeThresholdFilter(
                            Heightmap.Types.fromName(string(field(o,"heightmap"),"heightmap")),
                            o.has("min_inclusive") ? integer(o,"min_inclusive") : Integer.MIN_VALUE,
                            o.has("max_inclusive") ? integer(o,"max_inclusive") : Integer.MAX_VALUE);
            case "minecraft:count_on_every_layer" ->
                    PlacementModifier.countOnEveryLayer(integer(o,"count"));
            case "minecraft:noise_based_count" ->
                    PlacementModifier.noiseBasedCount(integer(o,"noise_to_count_ratio"),
                            number(o,"noise_factor"), o.has("noise_offset") ? number(o,"noise_offset") : 0.0);
            case "minecraft:noise_threshold_count" ->
                    PlacementModifier.noiseThresholdCount(number(o,"noise_level"),
                            integer(o,"below_noise"), integer(o,"above_noise"));
            case "minecraft:fixed_placement" -> {
                var list = new ArrayList<Feature.Pos>();
                for (var el : array(o,"positions")) {
                    var arr = el.getAsJsonArray();
                    if (arr.size() != 3) throw new IllegalArgumentException("Expected [x,y,z] position");
                    list.add(new Feature.Pos(integer(arr.get(0),"x"), integer(arr.get(1),"y"), integer(arr.get(2),"z")));
                }
                yield PlacementModifier.fixedPlacement(list);
            }
            default -> Objects.requireNonNull(modifierTypes.parse(JsonOps.INSTANCE,o)
                    .getOrThrow(error -> new IllegalArgumentException(type+": "+error))
                    .compile(id -> Objects.requireNonNull(states.apply(id),"Missing placement state "+id)),
                    "Missing placement modifier "+type);
        };
    }

    private static Feature.Pos pos(JsonObject o) {
        return new Feature.Pos(integer(o,"x"),integer(o,"y"),integer(o,"z"));
    }

    private StructureTemplate<S> template(FishTemplateData data) {
        var o = data.toJson().getAsJsonObject();
        var blocks = new ArrayList<StructureTemplate.Block<S>>();
        for (var element : array(o,"blocks")) {
            var b = element.getAsJsonObject();
            blocks.add(new StructureTemplate.Block<>(pos(b),terrainState(field(b,"state"),"state")));
        }
        var joints = new ArrayList<StructureTemplate.Connector>();
        if (o.has("connectors")) for (var element : array(o,"connectors")) {
            var c = element.getAsJsonObject();
            String pool = c.has("pool") ? Identifier.parse(string(c.get("pool"),"pool")).toString() : "";
            joints.add(new StructureTemplate.Connector(pos(c),integer(c,"face"),string(field(c,"name"),"name"),
                    pool.isEmpty() ? "" : string(field(c,"target"),"target"),pool));
        }
        return new StructureTemplate<>(blocks,joints);
    }

    private static boolean triangular(JsonObject o) {
        if (!o.has("spread_type")) return false;
        return switch (string(o.get("spread_type"),"spread_type")) {
            case "linear" -> false;
            case "triangular" -> true;
            default -> throw new IllegalArgumentException("Invalid spread_type");
        };
    }

    private List<StructureTemplate.Processor<S>> compileProcessors(List<StructureProcessorData> rules) {
        var result = new ArrayList<StructureTemplate.Processor<S>>();
        for (var entry : rules) {
            if (entry instanceof StructureProcessorData.Replacement rule) {
                S from = Objects.requireNonNull(states.apply(rule.from()),rule.from().toString());
                S to = Objects.requireNonNull(states.apply(rule.to()),rule.to().toString());
                result.add((pos,state) -> from.equals(state) ? to : state);
                continue;
            }
            var object = entry.toJson().getAsJsonObject();
            var procType = Identifier.parse(string(field(object,"processor_type"),"processor_type")).toString();
            switch (procType) {
                    case "minecraft:nop" -> result.add((pos, state) -> state);
                    case "minecraft:block_ignore" -> {
                        var ignored = new HashSet<S>();
                        for (var block : array(object,"blocks")) ignored.add(terrainState(block,"blocks"));
                        result.add((pos, state) -> ignored.contains(state) ? null : state);
                    }
                    case "minecraft:block_rot" -> {
                        float integrity = value(object,"integrity");
                        if (integrity < 0 || integrity > 1) throw new IllegalArgumentException("Invalid integrity");
                        Set<S> rottable = null;
                        if (object.has("rottable_blocks")) {
                            rottable = new HashSet<>();
                            var rb = object.get("rottable_blocks");
                            if (rb.isJsonArray()) for (var b : rb.getAsJsonArray()) rottable.add(terrainState(b,"rottable_blocks"));
                            else rottable.add(terrainState(rb,"rottable_blocks"));
                        }
                        var filter = rottable;
                        result.add(new StructureTemplate.Processor<S>() {
                            @Override public S process(Feature.Pos abs, S state) { return state; }
                            @Override public S process(RegionView<S> region, net.minecraft.util.RandomSource rnd, Feature.Pos abs, S state) {
                                if (filter != null && !filter.contains(state)) return state;
                                return rnd.nextFloat() < integrity ? state : null;
                            }
                        });
                    }
                    case "minecraft:protected_blocks" -> {
                        var val = field(object,"value");
                        if (val.isJsonPrimitive() && val.getAsString().startsWith("#")) {
                            var tagId = Identifier.parse(val.getAsString().substring(1));
                            result.add(new StructureTemplate.Processor<S>() {
                                @Override public S process(Feature.Pos abs, S state) { return state; }
                                @Override public S process(RegionView<S> region, net.minecraft.util.RandomSource rnd, Feature.Pos abs, S state) {
                                    if (!region.heights().contains(abs.y())) return state;
                                    return PlacementContext.of(region).matchesTag(tagId, region.get(abs.x(), abs.y(), abs.z())) ? null : state;
                                }
                            });
                        } else {
                            var protectedStates = new HashSet<S>();
                            if (val.isJsonArray()) for (var b : val.getAsJsonArray()) protectedStates.add(terrainState(b,"value"));
                            else protectedStates.add(terrainState(val,"value"));
                            result.add(new StructureTemplate.Processor<S>() {
                                @Override public S process(Feature.Pos abs, S state) { return state; }
                                @Override public S process(RegionView<S> region, net.minecraft.util.RandomSource rnd, Feature.Pos abs, S state) {
                                    if (!region.heights().contains(abs.y())) return state;
                                    return protectedStates.contains(region.get(abs.x(), abs.y(), abs.z())) ? null : state;
                                }
                            });
                        }
                    }
                    case "minecraft:gravity" -> {
                        var hm = Heightmap.Types.fromName(string(field(object,"heightmap"),"heightmap"));
                        int offset = object.has("offset") ? integer(object,"offset") : 0;
                        result.add(new StructureTemplate.Processor<S>() {
                            @Override public S process(Feature.Pos abs, S state) { return state; }
                            @Override public int adjustY(RegionView<S> region, Feature.Pos origin) {
                                return PlacementContext.of(region).height(region, hm, origin.x(), origin.z()) + offset;
                            }
                        });
                    }
                    case "minecraft:rule" -> {
                        record CompiledRule<S>(RuleCheck<S> input, RuleCheck<S> location, S output) {}
                        var compiled = new ArrayList<CompiledRule<S>>();
                        for (var rEl : array(object,"rules")) {
                            var ro = rEl.getAsJsonObject();
                            var input = ruleTest(field(ro,"input_predicate").getAsJsonObject());
                            var loc = ro.has("location_predicate")
                                    ? ruleTest(ro.getAsJsonObject("location_predicate"))
                                    : (RuleCheck<S>) (region, rnd, s) -> true;
                            S out = terrainState(field(ro,"output_state"),"output_state");
                            compiled.add(new CompiledRule<>(input, loc, out));
                        }
                        result.add(new StructureTemplate.Processor<S>() {
                            @Override public S process(Feature.Pos abs, S state) { return state; }
                            @Override public S process(RegionView<S> region, net.minecraft.util.RandomSource rnd, Feature.Pos abs, S state) {
                                S existing = region.heights().contains(abs.y()) ? region.get(abs.x(), abs.y(), abs.z()) : state;
                                for (var r : compiled) {
                                    if (r.input.test(region, rnd, state) && r.location.test(region, rnd, existing)) {
                                        return r.output;
                                    }
                                }
                                return state;
                            }
                        });
                    }
                    default -> {
                        var definition = processorTypes.parse(JsonOps.INSTANCE,object).getOrThrow(error ->
                                new IllegalArgumentException("processors["+result.size()+"]: "+error));
                        result.add(Objects.requireNonNull(definition.compile(id ->
                                Objects.requireNonNull(states.apply(id),"Missing processor state "+id)),
                                "Missing structure processor"));
                    }
                }
        }
        return List.copyOf(result);
    }

    @FunctionalInterface
    private interface RuleCheck<S> {
        boolean test(RegionView<S> region, net.minecraft.util.RandomSource random, S state);
    }

    private RuleCheck<S> ruleTest(JsonObject o) {
        var type = Identifier.parse(string(field(o,"predicate_type"),"predicate_type")).toString();
        return switch (type) {
            case "minecraft:always_true" -> (r, rnd, s) -> true;
            case "minecraft:block_match" -> {
                S target = terrainState(field(o,"block"),"block");
                yield (r, rnd, s) -> target.equals(s);
            }
            case "minecraft:blockstate_match" -> {
                S target = terrainState(field(o,"block_state"),"block_state");
                yield (r, rnd, s) -> target.equals(s);
            }
            case "minecraft:tag_match" -> {
                String raw = string(field(o,"tag"),"tag");
                var tagId = Identifier.parse(raw.startsWith("#") ? raw.substring(1) : raw);
                yield (r, rnd, s) -> PlacementContext.of(r).matchesTag(tagId, s);
            }
            case "minecraft:random_block_match" -> {
                S target = terrainState(field(o,"block"),"block");
                float prob = value(o,"probability");
                yield (r, rnd, s) -> target.equals(s) && rnd.nextFloat() < prob;
            }
            case "minecraft:random_blockstate_match" -> {
                S target = terrainState(field(o,"block_state"),"block_state");
                float prob = value(o,"probability");
                yield (r, rnd, s) -> target.equals(s) && rnd.nextFloat() < prob;
            }
            default -> throw new IllegalArgumentException("Unsupported rule test " + type);
        };
    }

    private Map<Identifier,StructureSet<S,Identifier>> structures(long seed, HolderLookup.Provider lookup,
                                                         Map<Type<?>,Map<Identifier,Document>> files,
                                                         Map<Identifier,StructureTemplate<S>> available,
                                                         Map<Identifier,List<StructureTemplate.Processor<S>>> processors) throws IOException {
        var pools = resolve(lookup,POOL,files.get(POOL),pool -> {
            for (var el : pool.elements()) {
                if (!el.empty()) {
                    require(available, el.location().orElseThrow());
                    el.processors().ifPresent(pid -> require(processors, pid));
                }
            }
            return pool;
        });
        var namedPools = new HashMap<String,JigsawPlacement.Pool>();
        for (var id : pools.keySet()) {
            var visited = new HashSet<Identifier>();
            for (var key = id; key != null; key = require(pools,key).fallback().orElse(null))
                if (!visited.add(key)) throw new IllegalArgumentException("Pool fallback cycle " + key);
            var pool = pools.get(id);
            var entries = pool.elements().stream().map(el -> el.empty()
                    ? new JigsawPlacement.Entry("", true, false, "")
                    : new JigsawPlacement.Entry(el.location().orElseThrow().toString(), false,
                            el.terrainMatching(), el.processors().map(Object::toString).orElse(""))).toList();
            namedPools.put(id.toString(), new JigsawPlacement.Pool(
                    pool.templates().stream().map(Object::toString).toList(),
                    entries,
                    pool.fallback().map(Object::toString).orElse("")));
        }
        var namedTemplates = new HashMap<String,StructureTemplate<S>>();
        var used = new HashSet<Identifier>();
        pools.values().forEach(pool -> used.addAll(pool.templates()));
        used.addAll(files.get(TEMPLATE).keySet());
        used.forEach(id -> {
            var t = available.get(id);
            for (var joint : t.connectors()) if (!joint.pool().isEmpty() && !namedPools.containsKey(joint.pool()))
                throw new IllegalArgumentException("Missing pool " + joint.pool() + " in template " + id);
            namedTemplates.put(id.toString(),t);
        });
        var namedProcessors = new HashMap<String,List<StructureTemplate.Processor<S>>>();
        processors.forEach((id, list) -> namedProcessors.put(id.toString(), list));
        var layout = new JigsawPlacement<>(namedTemplates, namedPools, namedProcessors);
        var definitions = resolve(lookup,STRUCTURE,files.get(STRUCTURE),def -> {
            require(processors,def.processors());
            if (require(pools,def.pool()).elements().isEmpty()) throw new IllegalArgumentException("Empty start pool");
            return def;
        });
        var setDefs = new LinkedHashMap<Identifier,SetDefinition>();
        var setRegistry = lookup.registryOrThrow(SET.key());
        files.get(SET).keySet().forEach(id -> setDefs.put(id, setRegistry.getValueOrThrow(id)));
        var rawPlacements = new LinkedHashMap<Identifier,StructurePlacement>();
        setDefs.forEach((id, set) -> {
            var o = set.placement().toJson().getAsJsonObject();
            String type = Identifier.parse(string(field(o,"type"),"type")).toString();
            var placement = switch (type) {
                case "minecraft:origin", "minecraft:dimension_origin" -> StructurePlacement.origin();
                case "minecraft:random_spread" -> StructurePlacement.randomSpread(integer(o,"spacing"),
                        integer(o,"separation"),integer(o,"salt"),triangular(o));
                case "minecraft:concentric_rings" -> StructurePlacement.concentricRings(seed,integer(o,"distance"),
                        integer(o,"spread"),integer(o,"count"));
                default -> Objects.requireNonNull(placementTypes.parse(JsonOps.INSTANCE,o)
                        .getOrThrow(IllegalArgumentException::new).compile(seed),"Missing structure placement");
            };
            rawPlacements.put(id, placement);
        });
        var sets = resolve(lookup,SET,files.get(SET),set -> {
            var entries = new ArrayList<StructureSet.Entry<S,Identifier>>();
            for (var choice : set.structures()) {
                var def = require(definitions,choice.structure());
                var pool = pools.get(def.pool());
                var rootEntries = pool.elements().stream().map(el -> el.empty()
                        ? new JigsawPlacement.Entry("", true, false, "")
                        : new JigsawPlacement.Entry(el.location().orElseThrow().toString(), false,
                                el.terrainMatching(), el.processors().map(Object::toString).orElse(""))).toList();
                var adjustment = net.minecraft.world.level.levelgen.structure.TerrainAdjustment.fromName(def.terrainAdaptation());
                entries.add(new StructureSet.Entry<>(choice.structure().toString(),choice.weight(),def.step(),adjustment,ctx -> {
                    int x = ctx.chunkX()*16+8, z = ctx.chunkZ()*16+8;
                    var origin = new Feature.Pos(x,ctx.column().apply(x,z).height(true),z);
                    var root = rootEntries.get(ctx.random().nextInt(rootEntries.size()));
                    return layout.layout(root,def.pool().toString(),origin,def.depth(),256,ctx.random());
                },processors.get(def.processors())));
            }
            var o = set.placement().toJson().getAsJsonObject();
            String type = Identifier.parse(string(field(o,"type"),"type")).toString();
            var placement = switch (type) {
                case "minecraft:origin", "minecraft:dimension_origin" -> StructurePlacement.origin();
                case "minecraft:random_spread" -> StructurePlacement.randomSpread(integer(o,"spacing"),
                        integer(o,"separation"),integer(o,"salt"),triangular(o));
                case "minecraft:concentric_rings" -> StructurePlacement.concentricRings(seed,integer(o,"distance"),
                        integer(o,"spread"),integer(o,"count"));
                default -> Objects.requireNonNull(placementTypes.parse(JsonOps.INSTANCE,o)
                        .getOrThrow(IllegalArgumentException::new).compile(seed),"Missing structure placement");
            };
            if (o.has("exclusion_zone")) {
                var ex = o.getAsJsonObject("exclusion_zone");
                var otherId = Identifier.parse(string(field(ex,"other_set"),"other_set"));
                int count = integer(ex,"chunk_count");
                var other = require(rawPlacements, otherId);
                placement = placement.excluding(other, count);
            }
            return new StructureSet<>(placement,entries);
        });
        return sets;
    }
}

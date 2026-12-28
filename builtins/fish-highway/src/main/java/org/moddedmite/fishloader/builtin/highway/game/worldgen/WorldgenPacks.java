package org.moddedmite.fishloader.builtin.highway.game.worldgen;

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
import net.neoforged.neoforge.common.conditions.ConditionContext;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.moddedmite.fishloader.api.Loader;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.*;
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
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.JsonFields.*;

/** One publisher per host palette. Pack roots contain data/, highest priority last. */
public final class WorldgenPacks<S> {
    public record Terrain<S>(Settings settings, NoiseRouter router, HeightRange heights, Optional<S> fluid,
                             MaterialRules.Rule<S> materials, Function<Aquifer.FluidPicker,Aquifer> aquifers) {
        public ChunkTerrainBuilder<S> builder(ChunkTerrainBuilder.Palette<S> palette,
                                               ChunkTerrainBuilder.Biomes biomes, int lavaLevel) {
            var resolved = new ChunkTerrainBuilder.Palette<>(palette.air(), fluid.orElse(palette.water()),
                    palette.lava(),palette.rock(),palette.solid(),palette.uncarvable());
            var picker = Aquifer.FluidPicker.global(settings.seaLevel(),lavaLevel);
            return new ChunkTerrainBuilder<>(router.finalDensity(),aquifers.apply(picker),resolved,biomes,materials);
        }
    }
    public record Snapshot<S>(HolderLookup.Provider lookup, DensityLibrary.Snapshot densities,
                              BiomeLibrary<Biome> biomes, FeatureSorter<S,Identifier> features,
                              Map<Identifier,Terrain<S>> terrain, Map<Identifier,StructureSet<S,Identifier>> structureSets,
                              Map<Identifier,List<WorldCarver>> biomeCarvers,
                              Map<Identifier,ChunkGenerator<S,Identifier,NBTTagCompound>> generators) {
        public List<StructureSet<S,Identifier>> structures() { return List.copyOf(structureSets.values()); }
        public List<StructureSet<S,Identifier>> structures(Identifier dimension) {
            var stem = lookup.registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
            return stem.structureSets().stream().map(key -> require(structureSets,key)).toList();
        }

        public ChunkGenerator<S,Identifier,NBTTagCompound> createGenerator(Identifier dimension,
                List<S> states,ChunkTerrainBuilder.Palette<S> palette,int lavaLevel) {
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
                    biomeCarvers,structures(),features).create(region,palette,lavaLevel);
        }

        public WorldgenPipeline<S,Identifier> pipeline(Identifier dimension, MemoryRegion<S> region,
                ChunkTerrainBuilder.Palette<S> palette, int lavaLevel) {
            return pipelineInput(dimension).create(region,palette,lavaLevel);
        }

        /** Extract on the owning thread. Audit extension callbacks separately before dispatch. */
        public PipelineInput<S> pipelineInput(Identifier dimension) {
            var stem = lookup.registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
            var type = lookup.registryOrThrow(DIMENSION_TYPE.key()).getValueOrThrow(stem.type());
            var generator = stem.generator();
            return new PipelineInput<>(densities.randomState().seed(),new HeightRange(type.minY(),type.height()),
                    settings(generator.settings()),
                    biomes.decode(generator.biomeSource().json().getAsJsonObject()),biomeCarvers,
                    structures(dimension),features);
        }

        public WorldCarver.Sources carvers(NoiseBiomeResolver<Identifier> source) {
            return (x,z) -> require(biomeCarvers,source.getNoiseBiome(x*4,0,z*4));
        }
        public Snapshot {
            generators = Map.copyOf(generators);
            biomeCarvers = Map.copyOf(biomeCarvers);
            terrain = Map.copyOf(terrain);
            structureSets = Collections.unmodifiableMap(new LinkedHashMap<>(structureSets));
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
            FeatureSorter<S,Identifier> features) {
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
            return new WorldgenPipeline<>(seed,region,source,builder,
                    (x,z) -> require(carvers,source.getNoiseBiome(x*4,0,z*4)),structures,features,config.heights(),
                    c -> biomeSource.createResolverForChunk(sampler,c.x()*4,heights.getMinSectionY()*4,c.z()*4,
                            4,heights.getSectionsCount()*4,4));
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
        var combined = lookup.withFallback(context.registries());
        return new ConditionalOps<>(JsonOps.INSTANCE,combined,new ConditionContext(combined,context::isModLoaded));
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
        return new ConditionContext(lookup, Loader.getInstance()::hasMod);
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
            var snapshot = decode(seed,algorithm,files,binary);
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
                             Map<Resource,List<Origin>> history) {}

    private static Selection select(List<Pack> packs,ICondition.IContext context,ConditionDiagnostics report) throws IOException {
        var ops = new ConditionalOps<>(JsonOps.INSTANCE, context.registries(), context);
        var history = new LinkedHashMap<Resource,List<Origin>>();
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
        return new Selection(files,binary,history);
    }

    @FunctionalInterface
    private interface TemplateSource<S> {
        StructureTemplate<S> load(BiFunction<Identifier,Map<String,String>,S> states) throws IOException;
    }

    /** Winning documents after priority and condition filtering. No source path or executable callback is persisted. */
    public record SavedPack(Map<Identifier,Map<Identifier,Node>> registries, Map<Identifier,String> templates,
                            Map<Identifier,List<Node>> maps) {
        public SavedPack {
            var tables = new TreeMap<Identifier,Map<Identifier,Node>>();
            registries.forEach((key,values) -> tables.put(key,Collections.unmodifiableMap(new TreeMap<>(values))));
            registries = Collections.unmodifiableMap(tables);
            templates = Collections.unmodifiableMap(new TreeMap<>(templates));
            var layers = new TreeMap<Identifier,List<Node>>();
            maps.forEach((key,values) -> layers.put(key,List.copyOf(values)));
            maps = Collections.unmodifiableMap(layers);
        }

        public static final Codec<SavedPack> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Identifier.CODEC,Codec.unboundedMap(Identifier.CODEC,Node.CODEC))
                        .fieldOf("registries").forGetter(SavedPack::registries),
                Codec.unboundedMap(Identifier.CODEC,Codec.STRING).fieldOf("templates").forGetter(SavedPack::templates),
                Codec.unboundedMap(Identifier.CODEC,Node.CODEC.listOf()).fieldOf("data_maps").forGetter(SavedPack::maps)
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
            var lookup = lookup(selected.files);
            lookup.registryOrThrow(LEVEL_STEM.key()).getValueOrThrow(dimension);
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
            var result = new SavedPack(values,binary,readMaps(lookup,packs,context,report));
            report.finish(null,new Gson()::toJson);
            return result;
        } catch (IOException | RuntimeException failure) {
            report.finish(failure,new Gson()::toJson);
            throw failure;
        }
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
        var snapshot = decode(seed,algorithm,files,binary);
        applyMaps(snapshot.lookup(),saved.maps,runtimeConditions());
        return snapshot;
    }

    private static HolderLookup.Provider lookup(Map<Type<?>,Map<Identifier,Document>> files) {
        var builder = new RegistrySetBuilder();
        for (var type : TYPES) load(builder,type,files.get(type));
        return builder.build();
    }

    private Snapshot<S> decode(long seed, WorldgenRandom.Algorithm algorithm,
                               Map<Type<?>,Map<Identifier,Document>> files, Map<Identifier,TemplateSource<S>> binary) throws IOException {
        var lookup = lookup(files);
        var noises = sources(lookup,NOISE,files.get(NOISE));
        var functions = sources(lookup,DENSITY,files.get(DENSITY));
        var bindings = new LinkedHashMap<NoiseSettings,DensityLibrary.Snapshot>();
        // Validate unreferenced density functions even when the pack has no terrain settings.
        var shared = !files.get(SETTINGS).isEmpty() ? null
                : new DensityLibrary(densityTypes).reload(seed,algorithm,noises,functions);
        var terrain = resolve(lookup,SETTINGS,files.get(SETTINGS),s -> {
            var graph = shared != null ? shared : bindings.computeIfAbsent(s.noise(),noise -> {
                var registry = densityTypes.forRange(new HeightRange(noise.minY(),noise.height()));
                return new DensityLibrary(registry).reload(seed,algorithm,noises,functions);
            });
            return terrain(s,graph,files.get(BIOME).keySet());
        });
        // Each Terrain owns its range-bound router. Keep the first graph for the legacy accessor.
        var density = shared != null ? shared : bindings.firstEntry().getValue();
        var features = resolve(lookup,FEATURE,files.get(FEATURE),this::feature);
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
        biomes.replaceAll((id, biome) -> applyEdits(id, biome, BiomeEdits.plan(id), placed.keySet(), carvers.keySet(), origins));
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
        var sets = structures(seed,lookup,files,binary);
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
            var source = generator.biomeSource().json().getAsJsonObject();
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
                        new FlatLevelSource<>(type,range,resolved.possibleBiomes(),layers,states));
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
            var custom = Objects.requireNonNull(definition.compile(new WorldgenTypes.Context<>(seed,physical,range,resolved,states)));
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
        return new Snapshot<>(lookup,density,library,sorter,terrain,sets,byBiome,generators);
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

    private static <T> void load(RegistrySetBuilder builder, Type<T> type, Map<Identifier,Document> paths) {
        var values = new LinkedHashMap<Identifier,T>();
        for (var entry : paths.entrySet()) {
            try {
                var json = entry.getValue().body();
                if (type == DIMENSION_TYPE) checkKeys(json.getAsJsonObject(),"min_y","height","logical_height",
                        "has_skylight","has_ceiling","coordinate_scale","ambient_light","skybox","attributes","has_fixed_time");
                if (type == LEVEL_STEM) {
                    var stem = json.getAsJsonObject();
                    checkKeys(stem,"type","generator","structure_sets");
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
        builder.add(type.key(),ctx -> values.forEach((id,v) -> ctx.register(ResourceKey.create(type.key(),id),v)));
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

    private Terrain<S> terrain(Settings s, DensityLibrary.Snapshot d, Set<Identifier> biomes) {
        var heights = new HeightRange(s.noise().minY(),s.noise().height());
        var fluid = s.defaultFluid().map(n -> terrainState(n.json(),"default_fluid"));
        var materials = s.materialRule().map(n -> rule(n.json().getAsJsonObject(),d,heights,biomes,0))
                .orElse(c -> null);
        Function<Aquifer.FluidPicker,Aquifer> factory = Aquifer::createDisabled;
        if (s.aquifers().isPresent()) {
            var o = s.aquifers().get().json().getAsJsonObject();
            var config = new Aquifer.Config(d.decode(field(o,"surface_level")),d.decode(field(o,"barrier")),
                    d.decode(field(o,"fluid_level_floodedness")),d.decode(field(o,"fluid_level_spread")),
                    d.decode(field(o,"lava")),d.decode(field(o,"exclusion")));
            var random = d.randomState().getOrCreateRandomFactory(Identifier.parse("minecraft:aquifer"));
            factory = picker -> new Aquifer.NoiseBasedAquifer(config,picker,random);
        }
        return new Terrain<>(s,d.router(s.router().json().getAsJsonObject()),heights,fluid,materials,factory);
    }

    private S terrainState(JsonElement json, String key) {
        if (json.isJsonObject()) {
            var o = json.getAsJsonObject();
            if (o.has("Properties")) throw new IllegalArgumentException("Unsupported properties in "+key);
            json = field(o,"Name");
        }
        var id = Identifier.parse(string(json,key));
        return Objects.requireNonNull(states.apply(id),"Missing "+key+" state "+id);
    }

    private MaterialRules.Rule<S> rule(JsonObject o, DensityLibrary.Snapshot d, HeightRange heights,
                                       Set<Identifier> biomes, int depth) {
        if (depth > 64) throw new IllegalArgumentException("Material rule nesting exceeds 64");
        var type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:block" -> MaterialRules.block(terrainState(field(o,"result_state"),"result_state"));
            case "minecraft:sequence" -> {
                var rules = new ArrayList<MaterialRules.Rule<S>>();
                for (var child : array(o,"sequence"))
                    rules.add(rule(child.getAsJsonObject(),d,heights,biomes,depth+1));
                yield MaterialRules.sequence(rules);
            }
            case "minecraft:condition" -> MaterialRules.condition(
                    condition(field(o,"if_true").getAsJsonObject(),d,heights,biomes),
                    rule(field(o,"then_run").getAsJsonObject(),d,heights,biomes,depth+1));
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

    private Predicate<MaterialRules.Context> condition(JsonObject o, DensityLibrary.Snapshot d,
                                                               HeightRange heights, Set<Identifier> biomes) {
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
            case "minecraft:simple" -> BlockStateProvider.simple(terrainState(field(o,"state"),"state"));
            case "minecraft:weighted" -> weighted(array(o,"entries"),"data");
            case "minecraft:rule_based" -> {
                var rules = new ArrayList<RuleBasedStateProvider.Rule<S>>();
                for (var element : array(o,"rules")) {
                    var rule = element.getAsJsonObject();
                    rules.add(new RuleBasedStateProvider.Rule<>(matching(rule,"if_true"),
                            provider(field(rule,"then"),depth+1)));
                }
                yield new RuleBasedStateProvider<>(o.has("fallback") ? provider(field(o,"fallback"),depth+1) : null,rules);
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

    private Feature<S> feature(Node node) {
        var o = node.json().getAsJsonObject();
        String type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:simple_block" -> Feature.simpleBlock(provider(o,"state"));
            case "minecraft:replace_single_block" -> Feature.replace(matching(o,"target"),provider(o,"state"));
            case "minecraft:ore" -> new OreFeature<>(matching(o,"target"),state(o,"state"),integer(o,"size"),
                    o.has("discard_chance_on_air_exposure") ? value(o,"discard_chance_on_air_exposure") : 0,
                    matching(o,"air"));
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

    private WorldCarver carver(Node node) {
        var o = node.json().getAsJsonObject();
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

    private PlacementModifier<S> modifier(Node node) {
        var o = node.json().getAsJsonObject();
        String type = Identifier.parse(string(field(o,"type"),"type")).toString();
        return switch (type) {
            case "minecraft:height_range" -> PlacementModifier.heightRange(height(field(o,"height").getAsJsonObject()));
            case "minecraft:block_predicate_filter" -> PlacementModifier.filter(matching(o,o.has("predicate") ? "predicate" : "state"));
            case "minecraft:random_chance" -> PlacementModifier.randomChance(value(o,"chance"));
            case "minecraft:count" -> PlacementModifier.count(integer(o,"count"));
            case "minecraft:in_square" -> PlacementModifier.inSquare();
            case "minecraft:rarity_filter" -> PlacementModifier.rarity(integer(o,"chance"));
            case "fish:offset" -> PlacementModifier.offset(integer(o,"x"),integer(o,"y"),integer(o,"z"));
            default -> Objects.requireNonNull(modifierTypes.parse(JsonOps.INSTANCE,o)
                    .getOrThrow(error -> new IllegalArgumentException(type+": "+error))
                    .compile(id -> Objects.requireNonNull(states.apply(id),"Missing placement state "+id)),
                    "Missing placement modifier "+type);
        };
    }

    private static Feature.Pos pos(JsonObject o) {
        return new Feature.Pos(integer(o,"x"),integer(o,"y"),integer(o,"z"));
    }

    private StructureTemplate<S> template(Node node) {
        var o = node.json().getAsJsonObject();
        var blocks = new ArrayList<StructureTemplate.Block<S>>();
        for (var element : array(o,"blocks")) {
            var b = element.getAsJsonObject();
            blocks.add(new StructureTemplate.Block<>(pos(b),state(b,"state")));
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

    private Map<Identifier,StructureSet<S,Identifier>> structures(long seed, HolderLookup.Provider lookup,
                                                         Map<Type<?>,Map<Identifier,Document>> files,
                                                         Map<Identifier,TemplateSource<S>> binary) throws IOException {
        var available = new HashMap<>(templates);
        for (var entry : binary.entrySet()) available.put(entry.getKey(),entry.getValue().load(templateStates));
        available.putAll(resolve(lookup,TEMPLATE,files.get(TEMPLATE),this::template));
        var pools = resolve(lookup,POOL,files.get(POOL),pool -> {
            for (var id : pool.templates()) require(available,id);
            return pool;
        });
        var namedPools = new HashMap<String,JigsawPlacement.Pool>();
        for (var id : pools.keySet()) {
            var visited = new HashSet<Identifier>();
            for (var key = id; key != null; key = require(pools,key).fallback().orElse(null))
                if (!visited.add(key)) throw new IllegalArgumentException("Pool fallback cycle " + key);
            var pool = pools.get(id);
            namedPools.put(id.toString(),new JigsawPlacement.Pool(pool.templates().stream().map(Object::toString).toList(),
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
        var layout = new JigsawPlacement<>(namedTemplates,namedPools);
        var processors = resolve(lookup,PROCESSORS,files.get(PROCESSORS),rules -> {
            var result = new ArrayList<StructureTemplate.Processor<S>>();
            for (var entry : rules) {
                if (entry instanceof CustomProcessor custom) {
                    var json = custom.node().json();
                    var object = json.getAsJsonObject();
                    if (Identifier.parse(string(field(object,"processor_type"),"processor_type")).toString()
                            .equals("minecraft:block_ignore")) {
                        var ignored = new HashSet<S>();
                        for (var block : array(object,"blocks")) ignored.add(terrainState(block,"blocks"));
                        result.add((pos,state) -> ignored.contains(state) ? null : state);
                        continue;
                    }
                    var definition = processorTypes.parse(JsonOps.INSTANCE,json).getOrThrow(error ->
                            new IllegalArgumentException("processors["+result.size()+"]: "+error));
                    result.add(Objects.requireNonNull(definition.compile(id ->
                            Objects.requireNonNull(states.apply(id),"Missing processor state "+id)),
                            "Missing structure processor"));
                    continue;
                }
                var rule = (Replacement) entry;
                S from = Objects.requireNonNull(states.apply(rule.from()),rule.from().toString());
                S to = Objects.requireNonNull(states.apply(rule.to()),rule.to().toString());
                result.add((pos,state) -> from.equals(state) ? to : state);
            }
            return List.copyOf(result);
        });
        var definitions = resolve(lookup,STRUCTURE,files.get(STRUCTURE),def -> {
            require(processors,def.processors());
            if (require(pools,def.pool()).templates().isEmpty()) throw new IllegalArgumentException("Empty start pool");
            return def;
        });
        var sets = resolve(lookup,SET,files.get(SET),set -> {
            var entries = new ArrayList<StructureSet.Entry<S,Identifier>>();
            for (var choice : set.structures()) {
                var def = require(definitions,choice.structure());
                var roots = pools.get(def.pool()).templates();
                entries.add(new StructureSet.Entry<>(choice.structure().toString(),choice.weight(),def.step(),def.terrainAdaptation().equals("beard_thin"),ctx -> {
                    int x = ctx.chunkX()*16+8, z = ctx.chunkZ()*16+8;
                    var origin = new Feature.Pos(x,ctx.column().apply(x,z).height(true),z);
                    var root = roots.get(ctx.random().nextInt(roots.size()));
                    return layout.layout(root.toString(),def.pool().toString(),origin,def.depth(),256,ctx.random());
                },processors.get(def.processors())));
            }
            var o = set.placement().json().getAsJsonObject();
            String type = Identifier.parse(string(field(o,"type"),"type")).toString();
            var placement = switch (type) {
                case "minecraft:origin" -> StructurePlacement.origin();
                case "minecraft:random_spread" -> StructurePlacement.randomSpread(integer(o,"spacing"),
                        integer(o,"separation"),integer(o,"salt"),triangular(o));
                case "minecraft:concentric_rings" -> StructurePlacement.concentricRings(seed,integer(o,"distance"),
                        integer(o,"spread"),integer(o,"count"));
                default -> Objects.requireNonNull(placementTypes.parse(JsonOps.INSTANCE,o)
                        .getOrThrow(IllegalArgumentException::new).compile(seed),"Missing structure placement");
            };
            return new StructureSet<>(placement,entries);
        });
        return sets;
    }
}

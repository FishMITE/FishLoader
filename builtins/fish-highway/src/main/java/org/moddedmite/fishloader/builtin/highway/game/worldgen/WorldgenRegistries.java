package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.google.gson.*;
import net.minecraft.world.level.dimension.*;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Shared wire types. Keep unresolved graph nodes immutable until seed and height are known. */
public final class WorldgenRegistries {
    private WorldgenRegistries() {}
    public record Type<T>(ResourceKey<Registry<T>> key, Codec<T> codec) {
        public Type(String name, Codec<T> codec) {
            this(ResourceKey.createRegistryKey(Identifier.parse("worldgen/"+name)),codec);
        }
    }
    public static final class Node {
        private final JsonElement value;
        public Node(JsonElement value) { this.value = value.deepCopy(); }
        public JsonElement json() { return value.deepCopy(); }
        public static final Codec<Node> CODEC = Codec.PASSTHROUGH.xmap(
                dynamic -> new Node(dynamic.convert(JsonOps.INSTANCE).getValue()),
                node -> new Dynamic<>(JsonOps.INSTANCE,node.json()));
    }
    public record Settings(NoiseSettings noise, int seaLevel, Node router, Optional<Node> defaultFluid,
                           Optional<Node> materialRule, Optional<Node> aquifers) {
        public Settings(NoiseSettings noise, int seaLevel, Node router) {
            this(noise,seaLevel,router,Optional.empty(),Optional.empty(),Optional.empty());
        }
    }
    public record Biome(List<List<Identifier>> features, List<Identifier> carvers) {
        public Biome(List<List<Identifier>> features) { this(features,List.of()); }
        public Biome { carvers = List.copyOf(carvers); features = features.stream().map(List::copyOf).toList(); }
    }
    public record Placement(Identifier feature, List<Node> placement) {
        public Placement { placement = List.copyOf(placement); }
    }
    public static final Type<NormalNoise> NOISE = new Type<>("noise",NormalNoise.CODEC);
    public static final Type<Node> DENSITY = new Type<>("density_function",Node.CODEC);
    public static final Type<Node> PARAMETERS = new Type<>("multi_noise_biome_source_parameter_list",Node.CODEC);
    public static final Type<Node> FEATURE = new Type<>("feature",Node.CODEC);
    public static final Type<Placement> PLACED = new Type<>("placed_feature",RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("feature").forGetter(Placement::feature),
            Node.CODEC.listOf().fieldOf("placement").forGetter(Placement::placement)).apply(i,Placement::new)));
    public static final Type<Node> CARVER = new Type<>("carver",Node.CODEC);
    public static final Type<Biome> BIOME = new Type<>("biome",RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.listOf().listOf().optionalFieldOf("features",List.of()).forGetter(Biome::features),
            Identifier.CODEC.listOf().optionalFieldOf("carvers",List.of()).forGetter(Biome::carvers)).apply(i,Biome::new)));
    public static final Type<Settings> SETTINGS = new Type<>("noise_settings",RecordCodecBuilder.create(i -> i.group(
            NoiseSettings.CODEC.fieldOf("noise").forGetter(Settings::noise),
            Codec.INT.fieldOf("sea_level").forGetter(Settings::seaLevel),
            Node.CODEC.fieldOf("noise_router").forGetter(Settings::router),
            Node.CODEC.optionalFieldOf("default_fluid").forGetter(Settings::defaultFluid),
            Node.CODEC.optionalFieldOf("material_rule").forGetter(Settings::materialRule),
            Node.CODEC.optionalFieldOf("aquifers").forGetter(Settings::aquifers)).apply(i,Settings::new)));
    public record Pool(List<Identifier> templates, java.util.Optional<Identifier> fallback) {
        public Pool {
            if (templates.size() > 4096) throw new IllegalArgumentException("Pool weight exceeds 4096");
            templates = List.copyOf(templates);
        }
    }
    public sealed interface ProcessorEntry permits Replacement, CustomProcessor {}
    public record Replacement(Identifier from, Identifier to) implements ProcessorEntry {}
    public record CustomProcessor(Node node) implements ProcessorEntry {
        public CustomProcessor {
            if (!node.json().isJsonObject() || !node.json().getAsJsonObject().has("processor_type"))
                throw new IllegalArgumentException("Missing processor_type");
        }
    }
    public record Structure(Identifier pool, Identifier processors, int depth, int step, String terrainAdaptation) {
        public Structure(Identifier pool, Identifier processors, int depth, int step) {
            this(pool,processors,depth,step,"none");
        }
        public Structure {
            if (!terrainAdaptation.equals("none") && !terrainAdaptation.equals("beard_thin"))
                throw new IllegalArgumentException("Unsupported terrain adaptation "+terrainAdaptation);
        }
    }
    public record Weighted(Identifier structure, int weight) {}
    public record SetDefinition(List<Weighted> structures, Node placement) {
        public SetDefinition { structures = List.copyOf(structures); }
    }
    public static final Type<Node> TEMPLATE = new Type<>("fish_template",Node.CODEC);
    private static final Codec<Pool> LEGACY_POOL = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.listOf().fieldOf("templates").forGetter(Pool::templates),
            Identifier.CODEC.optionalFieldOf("fallback").forGetter(Pool::fallback)).apply(i,Pool::new));
    public record SingleElement(Identifier location) {}
    public record PoolElement(SingleElement element, int weight) {}
    private static final Codec<SingleElement> SINGLE = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("location").forGetter(SingleElement::location),
            Codec.STRING.fieldOf("element_type").forGetter(e -> "minecraft:single_pool_element"),
            Codec.STRING.fieldOf("projection").forGetter(e -> "rigid"),
            Codec.STRING.listOf().optionalFieldOf("processors",List.of()).forGetter(e -> List.of())
    ).apply(i,(id,type,projection,processors) -> {
        if (!Identifier.parse(type).toString().equals("minecraft:single_pool_element")
                || !projection.equals("rigid") || !processors.isEmpty())
            throw new IllegalArgumentException("Expected rigid single_pool_element without local processors");
        return new SingleElement(id);
    }));
    private static final Codec<PoolElement> ELEMENT = RecordCodecBuilder.create(i -> i.group(
            SINGLE.fieldOf("element").forGetter(PoolElement::element),
            Codec.intRange(1,150).fieldOf("weight").forGetter(PoolElement::weight)).apply(i,PoolElement::new));
    private static final Codec<Pool> ELEMENT_POOL = RecordCodecBuilder.create(i -> i.group(
            ELEMENT.listOf().fieldOf("elements").forGetter(pool -> pool.templates.stream()
                    .map(id -> new PoolElement(new SingleElement(id),1)).toList()),
            Identifier.CODEC.optionalFieldOf("fallback").forGetter(Pool::fallback)
    ).apply(i,(elements,fallback) -> {
        var ids = new java.util.ArrayList<Identifier>();
        for (var entry : elements) {
            if (ids.size()+entry.weight > 4096) throw new IllegalArgumentException("Pool weight exceeds 4096");
            ids.addAll(java.util.Collections.nCopies(entry.weight,entry.element.location));
        }
        return new Pool(ids,fallback);
    }));
    public static final Type<Pool> POOL = new Type<>("template_pool",Node.CODEC.flatXmap(node -> {
        var json = node.json().getAsJsonObject();
        if (json.has("elements") && json.has("templates")) return DataResult.error(() -> "Ambiguous template pool");
        return (json.has("elements") ? ELEMENT_POOL : LEGACY_POOL).parse(JsonOps.INSTANCE,json);
    },pool -> ELEMENT_POOL.encodeStart(JsonOps.INSTANCE,pool).map(Node::new)));
    private static final Codec<Replacement> REPLACE = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("from").forGetter(Replacement::from),
            Identifier.CODEC.fieldOf("to").forGetter(Replacement::to)).apply(i,Replacement::new));
    // A typed entry must never fall back to a legacy replacement, even when it has from/to fields.
    private static final Codec<ProcessorEntry> PROCESSOR = Node.CODEC.flatXmap(node -> {
        var json = node.json();
        if (json.isJsonObject() && json.getAsJsonObject().has("processor_type"))
            return DataResult.success(new CustomProcessor(node));
        return REPLACE.parse(JsonOps.INSTANCE,json).map(value -> value);
    }, entry -> switch (entry) {
        case Replacement replacement -> REPLACE.encodeStart(JsonOps.INSTANCE,replacement).map(Node::new);
        case CustomProcessor custom -> DataResult.success(custom.node());
    });
    public static final Type<List<ProcessorEntry>> PROCESSORS = new Type<>("processor_list",
            PROCESSOR.listOf().fieldOf("processors").codec().xmap(List::copyOf,List::copyOf));
    public static final Type<Structure> STRUCTURE = new Type<>("structure",RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("start_pool").forGetter(Structure::pool),
            Identifier.CODEC.fieldOf("processors").forGetter(Structure::processors),
            Codec.intRange(0,32).fieldOf("size").forGetter(Structure::depth),
            Codec.intRange(0,255).fieldOf("step").forGetter(Structure::step),
            Codec.STRING.optionalFieldOf("terrain_adaptation","none").forGetter(Structure::terrainAdaptation)).apply(i,Structure::new)));
    private static final Codec<Weighted> WEIGHTED = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("structure").forGetter(Weighted::structure),
            Codec.intRange(1,1000000).fieldOf("weight").forGetter(Weighted::weight)).apply(i,Weighted::new));
    public static final Type<SetDefinition> SET = new Type<>("structure_set",RecordCodecBuilder.create(i -> i.group(
            WEIGHTED.listOf().fieldOf("structures").forGetter(SetDefinition::structures),
            Node.CODEC.fieldOf("placement").forGetter(SetDefinition::placement)).apply(i,SetDefinition::new)));
    public static final Type<DimensionType> DIMENSION_TYPE = new Type<>(
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:dimension_type")),DimensionType.DIRECT_CODEC);
    public static final Type<LevelStem> LEVEL_STEM = new Type<>(
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:dimension")),LevelStem.CODEC);
    public static final List<Type<?>> TYPES = List.of(NOISE,DENSITY,PARAMETERS,FEATURE,PLACED,CARVER,BIOME,SETTINGS,TEMPLATE,POOL,PROCESSORS,STRUCTURE,SET,DIMENSION_TYPE,LEVEL_STEM);
}

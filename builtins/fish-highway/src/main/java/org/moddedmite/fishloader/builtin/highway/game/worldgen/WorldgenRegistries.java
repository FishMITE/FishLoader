package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.google.gson.*;
import net.minecraft.world.level.dimension.*;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.biome.Biome.ClimateSettings;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.resources.*;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.data.*;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Shared wire types backed by strongly-typed bidirectional Codecs. */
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
    public record Settings(NoiseSettings noise, int seaLevel, NoiseRouterData router,
                           Optional<BlockStateData> defaultFluid,
                           Optional<MaterialRuleData> materialRule,
                           Optional<AquiferConfigData> aquifers, boolean disableMobGeneration) {
        public net.minecraft.world.level.levelgen.VerticalAnchor.Context anchorContext() {
            return new net.minecraft.world.level.levelgen.VerticalAnchor.Context(noise.minY(), noise.height(), seaLevel);
        }
        public Settings(NoiseSettings noise, int seaLevel, NoiseRouterData router) {
            this(noise,seaLevel,router,Optional.empty(),Optional.empty(),Optional.empty(),false);
        }
    }
    public static final class Biome implements net.minecraft.world.level.biome.Biome {
        private final ModifiableBiomeInfo modifiableBiomeInfo;

        public Biome(ClimateSettings climateSettings, EnvironmentAttributeMap attributes, BiomeSpecialEffects effects,
                     BiomeGenerationSettings generationSettings) {
            this.modifiableBiomeInfo = new ModifiableBiomeInfo(new ModifiableBiomeInfo.BiomeInfo(
                    climateSettings, attributes, effects, generationSettings));
        }

        @Override public ModifiableBiomeInfo modifiableBiomeInfo() { return modifiableBiomeInfo; }
    }
    public static final Type<NormalNoise> NOISE = new Type<>("noise",NormalNoise.CODEC);
    public static final Type<DensityFunctionData> DENSITY = new Type<>("density_function",DensityFunctionData.CODEC);
    public static final Type<ClimateParameterListData> PARAMETERS = new Type<>("multi_noise_biome_source_parameter_list",ClimateParameterListData.CODEC);
    public static final Type<BlockStateProvider> BLOCK_STATE_PROVIDER = new Type<>(Registries.BLOCK_STATE_PROVIDER,
            Codec.lazyInitialized(() -> BlockStateProvider.DIRECT_CODEC));
    public static final Type<FeatureData> FEATURE = new Type<>(Registries.FEATURE, FeatureData.CODEC);
    public static final Type<PlacedFeature> PLACED = new Type<>(Registries.PLACED_FEATURE, PlacedFeature.DIRECT_CODEC);
    public static final Type<WorldCarver> CARVER = new Type<>(Registries.CARVER, WorldCarver.DIRECT_CODEC);
    public static final Type<MaterialRuleData> MATERIAL_RULE = new Type<>("material_rule",MaterialRuleData.CODEC);
    public static final Type<MaterialConditionData> MATERIAL_CONDITION = new Type<>("material_condition",MaterialConditionData.CODEC);
    public static final Type<Biome> BIOME = new Type<>("biome",RecordCodecBuilder.create(i -> i.group(
            ClimateSettings.CODEC.forGetter(b -> b.modifiableBiomeInfo().getOriginalBiomeInfo().climateSettings()),
            EnvironmentAttributeMap.CODEC_ONLY_POSITIONAL.optionalFieldOf("attributes", EnvironmentAttributeMap.EMPTY).forGetter(b -> b.modifiableBiomeInfo().getOriginalBiomeInfo().attributes()),
            BiomeSpecialEffects.CODEC.fieldOf("effects").forGetter(b -> b.modifiableBiomeInfo().getOriginalBiomeInfo().effects()),
            BiomeGenerationSettings.CODEC.forGetter(b -> b.modifiableBiomeInfo().getOriginalBiomeInfo().generationSettings())).apply(i,Biome::new)));
    public static final Type<Settings> SETTINGS = new Type<>("noise_settings",RecordCodecBuilder.create(i -> i.group(
            NoiseSettings.CODEC.fieldOf("noise").forGetter(Settings::noise),
            Codec.INT.fieldOf("sea_level").forGetter(Settings::seaLevel),
            NoiseRouterData.CODEC.fieldOf("noise_router").forGetter(Settings::router),
            BlockStateData.CODEC.optionalFieldOf("default_fluid").forGetter(Settings::defaultFluid),
            MaterialRuleData.CODEC.optionalFieldOf("material_rule").forGetter(Settings::materialRule),
            AquiferConfigData.CODEC.optionalFieldOf("aquifers").forGetter(Settings::aquifers),
            Codec.BOOL.optionalFieldOf("disable_mob_generation",false).forGetter(Settings::disableMobGeneration)).apply(i,Settings::new)));
    public record PoolElementDef(boolean empty, Optional<Identifier> location, boolean terrainMatching,
                                 Optional<Identifier> processors) {
        public PoolElementDef(Identifier location) {
            this(false, Optional.of(location), false, Optional.empty());
        }
        public static PoolElementDef single(Identifier location, boolean terrainMatching, Identifier processors) {
            return new PoolElementDef(false, Optional.of(location), terrainMatching, Optional.ofNullable(processors));
        }
    }
    public record Pool(List<Identifier> templates, List<PoolElementDef> elements, java.util.Optional<Identifier> fallback) {
        public Pool(List<Identifier> templates, java.util.Optional<Identifier> fallback) {
            this(templates, templates.stream().map(PoolElementDef::new).toList(), fallback);
        }
        public Pool {
            if (elements.size() > 4096) throw new IllegalArgumentException("Pool weight exceeds 4096");
            templates = List.copyOf(templates);
            elements = List.copyOf(elements);
        }
    }
    public record Structure(Identifier pool, Identifier processors, int depth, int step, String terrainAdaptation) implements net.minecraft.world.level.levelgen.structure.Structure {
        public Structure(Identifier pool, Identifier processors, int depth, int step) {
            this(pool,processors,depth,step,"none");
        }
        public Structure(Identifier pool, Identifier processors, int depth, int step, TerrainAdjustment adjustment) {
            this(pool,processors,depth,step,adjustment.getSerializedName());
        }
        public Structure {
            TerrainAdjustment.fromName(terrainAdaptation);
        }
    }
    public record Weighted(Identifier structure, int weight) {}
    public record SetDefinition(List<Weighted> structures, StructurePlacementData placement) {
        public SetDefinition { structures = List.copyOf(structures); }
    }
    public static final Type<FishTemplateData> TEMPLATE = new Type<>(
            ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("fish", "worldgen/template")), FishTemplateData.CODEC);
    private static final Codec<Pool> LEGACY_POOL = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.listOf().fieldOf("templates").forGetter(Pool::templates),
            Identifier.CODEC.optionalFieldOf("fallback").forGetter(Pool::fallback)).apply(i,Pool::new));
    private static final Codec<PoolElementDef> SINGLE = Node.CODEC.flatXmap(node -> {
        var o = node.json().getAsJsonObject();
        var type = Identifier.parse(o.get("element_type").getAsString()).toString();
        if (type.equals("minecraft:empty_pool_element")) {
            return DataResult.success(new PoolElementDef(true, Optional.empty(), false, Optional.empty()));
        }
        if (!type.equals("minecraft:single_pool_element")) {
            return DataResult.error(() -> "Unsupported element_type " + type);
        }
        var location = Identifier.parse(o.get("location").getAsString());
        String projection = o.has("projection") ? o.get("projection").getAsString() : "rigid";
        if (!projection.equals("rigid") && !projection.equals("terrain_matching")) {
            return DataResult.error(() -> "Unsupported projection " + projection);
        }
        Optional<Identifier> proc = Optional.empty();
        if (o.has("processors")) {
            var p = o.get("processors");
            if (p.isJsonPrimitive() && p.getAsJsonPrimitive().isString()) {
                proc = Optional.of(Identifier.parse(p.getAsString()));
            } else if (p.isJsonArray()) {
                if (!p.getAsJsonArray().isEmpty()) {
                    return DataResult.error(() -> "Inline processor list arrays are not supported; use processor_list ID");
                }
            } else {
                return DataResult.error(() -> "Invalid processors field");
            }
        }
        return DataResult.success(new PoolElementDef(false, Optional.of(location), projection.equals("terrain_matching"), proc));
    }, def -> {
        var o = new JsonObject();
        if (def.empty()) {
            o.addProperty("element_type", "minecraft:empty_pool_element");
        } else {
            o.addProperty("element_type", "minecraft:single_pool_element");
            o.addProperty("location", def.location().orElseThrow().toString());
            o.addProperty("projection", def.terrainMatching() ? "terrain_matching" : "rigid");
            if (def.processors().isPresent()) {
                o.addProperty("processors", def.processors().get().toString());
            } else {
                o.add("processors", new JsonArray());
            }
        }
        return DataResult.success(new Node(o));
    });
    public record PoolElement(PoolElementDef element, int weight) {}
    private static final Codec<PoolElement> ELEMENT = RecordCodecBuilder.create(i -> i.group(
            SINGLE.fieldOf("element").forGetter(PoolElement::element),
            Codec.intRange(1,150).fieldOf("weight").forGetter(PoolElement::weight)).apply(i,PoolElement::new));
    private static final Codec<Pool> ELEMENT_POOL = RecordCodecBuilder.create(i -> i.group(
            ELEMENT.listOf().fieldOf("elements").forGetter(pool -> pool.elements.stream()
                    .map(def -> new PoolElement(def,1)).toList()),
            Identifier.CODEC.optionalFieldOf("fallback").forGetter(Pool::fallback)
    ).apply(i,(elements,fallback) -> {
        var defs = new java.util.ArrayList<PoolElementDef>();
        var ids = new java.util.ArrayList<Identifier>();
        for (var entry : elements) {
            if (defs.size()+entry.weight > 4096) throw new IllegalArgumentException("Pool weight exceeds 4096");
            defs.addAll(java.util.Collections.nCopies(entry.weight,entry.element));
            if (!entry.element.empty()) {
                ids.addAll(java.util.Collections.nCopies(entry.weight,entry.element.location().orElseThrow()));
            }
        }
        return new Pool(ids,defs,fallback);
    }));
    public static final Type<Pool> POOL = new Type<>("template_pool",Node.CODEC.flatXmap(node -> {
        var json = node.json().getAsJsonObject();
        if (json.has("elements") && json.has("templates")) return DataResult.error(() -> "Ambiguous template pool");
        return (json.has("elements") ? ELEMENT_POOL : LEGACY_POOL).parse(JsonOps.INSTANCE,json);
    },pool -> ELEMENT_POOL.encodeStart(JsonOps.INSTANCE,pool).map(Node::new)));
    public static final Type<List<StructureProcessorData>> PROCESSORS = new Type<>("processor_list",
            StructureProcessorData.CODEC.listOf().fieldOf("processors").codec().xmap(List::copyOf,List::copyOf));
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
            StructurePlacementData.CODEC.fieldOf("placement").forGetter(SetDefinition::placement)).apply(i,SetDefinition::new)));
    public static final Type<DimensionType> DIMENSION_TYPE = new Type<>(
            net.minecraft.core.registries.Registries.DIMENSION_TYPE,DimensionType.DIRECT_CODEC);
    public static final Type<LevelStem> LEVEL_STEM = new Type<>(
            ResourceKey.createRegistryKey(Identifier.parse("minecraft:dimension")),LevelStem.CODEC);
    public static final List<Type<?>> TYPES = List.of(NOISE,DENSITY,PARAMETERS,BLOCK_STATE_PROVIDER,FEATURE,PLACED,CARVER,BIOME,MATERIAL_RULE,MATERIAL_CONDITION,SETTINGS,TEMPLATE,POOL,PROCESSORS,STRUCTURE,SET,DIMENSION_TYPE,LEVEL_STEM);
}

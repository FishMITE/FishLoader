package example;

import com.google.gson.JsonParser;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.common.crafting.*;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.resources.RegistryValidator;
import net.minecraft.resources.ResourceKey;
import net.fabricmc.api.ModInitializer;
import org.moddedmite.fishloader.api.Loader;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctionCompiler;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import com.mojang.datafixers.util.Pair;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain.BasicTerrain;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityLibrary;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;
import java.util.List;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.WorldgenPipeline;
import com.mojang.serialization.Codec;

/** Compiled against the distribution alone. No world creation or generator registration. */
public final class WorldgenMod implements ModInitializer {
    private record Layer(int top) implements DensitySampler {
        public float sampleValue(int x,int y,int z) { return top-y; }
    }
    static final RecipeType<Cut> CUTTING = new RecipeType<>() {};
    private static RecipeSerializer<Cut> cutter, secondCutter;
    private static final IngredientType<Batch> BATCH = new IngredientType<>(
            Codec.intRange(1,64).fieldOf("minimum").xmap(Batch::new, Batch::minimum));

    private record Batch(int minimum) implements ICustomIngredient {
        public boolean isSimple() { return false; }
        public boolean test(ItemStack stack) {
            return stack.stackSize >= minimum && stack.getItem() == net.minecraft.Item.ingotCopper;
        }
        public java.util.stream.Stream<Holder<net.minecraft.Item>> items() {
            return java.util.stream.Stream.of(net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .get(Identifier.parse("mite:copper_ingot")).orElseThrow());
        }
        public IngredientType<Batch> getType() { return BATCH; }
    }

    record Cut(Holder<Holder<Integer>> offer, Ingredient ingredient, boolean alternate) implements Recipe<SingleRecipeInput> {
        public RecipeType<Cut> getType() { return CUTTING; }
        public RecipeSerializer<Cut> getSerializer() { return alternate ? secondCutter : cutter; }
        public boolean matches(SingleRecipeInput input, net.minecraft.World world) { return ingredient.test(input.item()); }
        public ItemStack assemble(SingleRecipeInput input) {
            return new ItemStack(net.minecraft.Item.copperNugget, offer.value().value());
        }
    }

    @Override public void onInitialize() {
        PayloadExample.register();
        CutterMenu.register();
        var prices = net.minecraft.resources.ResourceKey.<Integer>createRegistryKey(Identifier.parse("worldgen_example:price"));
        var offers = ResourceKey.<Holder<Integer>>createRegistryKey(Identifier.parse("worldgen_example:offer"));
        var bus = org.moddedmite.fishloader.api.event.ModEvents.get("worldgen_example");
        var kinds = DeferredRegister.create(Registries.RECIPE_TYPE, "workshop");
        kinds.register("cutting", () -> CUTTING);
        kinds.register(bus);
        var ingredients = DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES, "workshop");
        ingredients.register("batch", () -> BATCH);
        ingredients.register(bus);
        var serializers = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "workshop");
        serializers.register("cut", () -> cutter = new RecipeSerializer<>(Codec.mapPair(
                RegistryFixedCodec.create(offers).fieldOf("offer"), Ingredient.CODEC.fieldOf("ingredient"))
                .xmap(p -> new Cut(p.getFirst(), p.getSecond(), false), c -> Pair.of(c.offer(), c.ingredient()))));
        serializers.register("trim", () -> secondCutter = new RecipeSerializer<>(Codec.mapPair(
                RegistryFixedCodec.create(offers).fieldOf("rate"), Ingredient.CODEC.fieldOf("input"))
                .xmap(p -> new Cut(p.getFirst(), p.getSecond(), true), c -> Pair.of(c.offer(), c.ingredient()))));
        serializers.register(bus);
        var materials = ResourceKey.<Integer>createRegistryKey(Identifier.parse("worldgen_example:material"));
        var copper = Identifier.parse("example:copper");
        var cost = net.neoforged.neoforge.registries.datamaps.DataMapType.builder(
                Identifier.parse("example:cost"), prices, Codec.INT).build();
        org.moddedmite.fishloader.api.event.ModEvents.get("worldgen_example").addListener(
                net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent.class, event -> event.register(cost));
        org.moddedmite.fishloader.api.event.ModEvents.get("worldgen_example").addListener(
                net.neoforged.neoforge.registries.NewDatapackRegistryEvent.class,
                event -> {
                    event.<Integer>worldRegistry(b -> b.key(materials).codec(Codec.INT).validator(RegistryValidator.nonEmpty()));
                    event.<Integer>reloadableRegistry(b -> b.key(prices).codec(Codec.INT).configurator(c -> c.maxId(0)));
                    event.<Holder<Integer>>reloadableRegistry(b -> b.key(offers).codec(RegistryFixedCodec.create(prices))
                            .validator((registry, errors) -> {
                                for (var price : registry) if (price.value() < 0)
                                    errors.put(offers, new IllegalArgumentException("Negative price"));
                            }));
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.event.AddServerReloadListenersEvent.class, event ->
                    event.addListener(Identifier.parse("worldgen_example:reload"), manager -> {
                        var file = manager.getResource(Identifier.parse("example:probe/reload.json"));
                        if (file.isPresent()) {
                            var lookup = event.getConditionContext().registries();
                            var price = lookup.getOrThrow(net.minecraft.resources.ResourceKey.create(offers, copper)).value();
                            if (price != lookup.getOrThrow(net.minecraft.resources.ResourceKey.create(prices, copper))
                                    || lookup.getOrThrow(net.minecraft.resources.ResourceKey.create(materials, copper)).value() != 8)
                                throw new AssertionError("Invalid registry layer");
                            int value = price.value();
                            if (!price.is(net.minecraft.tags.TagKey.create(prices, Identifier.parse("example:common")))
                                    || price.getData(cost) != null)
                                throw new AssertionError("Missing bound dynamic tag or premature data map publication");
                            if (value != net.minecraft.util.StrictJsonParser.parse(file.get().readAllAsString()).getAsJsonObject().get("revision").getAsInt()) throw new AssertionError(value);
                            System.out.println("External reload " + value);
                        }
                    }));
        if (DensitySampler.class.getClassLoader() != Identifier.class.getClassLoader()
                || DensityTypes.class.getClassLoader() != getClass().getClassLoader()
                || DensitySampler.class.getClassLoader() == getClass().getClassLoader()) {
            throw new AssertionError("Worldgen API and game class loader ownership");
        }
        var codecs = net.neoforged.neoforge.registries.DeferredRegister.create(
                net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS, "example");
        codecs.register(SpellRegistered.ID.getPath(), () -> SpellRegistered.CODEC);
        codecs.register(org.moddedmite.fishloader.api.event.ModEvents.get("worldgen_example"));
        var container = Loader.getInstance().getModContainer("worldgen_example").orElseThrow();
        var root = container.findPath("data").orElseThrow().getParent();
        try {
            PackCheck.verify(PackCheck.packs().reload(123,WorldgenRandom.Algorithm.XOROSHIRO,List.of(root)));
        } catch (IOException e) {
            throw new UncheckedIOException("Reading worldgen_example resources",e);
        }
        DensitySampler constant = new DensityFunctions.Constant(0.25f);
        if (constant.sampleValue(1, -1, 2) != 0.25f) throw new AssertionError("Constant sampler");
        var id = Identifier.parse("example:layer");
        var snapshot = new DensityTypes().build().reload(List.of(new DensityLibrary.Source(id, "mod", JsonParser.parseString("""
                {"type":"gradient","axis":"y","from_coordinate":-4,"to_coordinate":4,"from_value":1,"to_value":-1}
                """))));
        var area = new MemoryRegion<>(new HeightRange(-16, 32), -1, 0, 0, 0, List.of("air", "stone", "water"));
        new BasicTerrain<>(2, "stone", "water", "air").fillChunk(area, -1, 0, snapshot.get(id));
        if (!area.get(-16, -1, 0).equals("stone") || !area.get(-1, 0, 15).equals("water")
                || !area.get(-1, 2, 15).equals("air")) throw new AssertionError("Unexpected terrain");
        var single = new PlacedFeature<>(Feature.simpleBlock(BlockStateProvider.simple("stone")),
                List.of(PlacementModifier.offset(1, 2, 1)));
        if (!new FeaturePlacer<>(area).place(single, WorldgenRandom.Algorithm.LEGACY.newInstance(7),
                new Feature.Pos(-16, 0, 0)) || !area.get(-15, 2, 1).equals("stone"))
            throw new AssertionError("Standalone placement");
        var noise = NormalNoise.builder().setBaseOctave(-5).setOctaveCount(4)
                .setAmplitudeModifier(1, 0).setAmplitudeModifier(3, 0.25).build()
                .create(WorldgenRandom.Algorithm.LEGACY.newInstance(-1234567890123L)
                        .forkPositional().fromHashOf("test:cloud"));
        if (Float.floatToRawIntBits(noise.get(0,0,0)) != 1042052998) throw new AssertionError("Noise mismatch");
        var graph = DensityFunctions.yClampedGradient(-4,4,1,-1).mul(2).clamp(-1,1);
        var depth = new DensityFunctionCompiler().getSampler(graph);
        var climate = new Climate.Sampler(constant, constant, constant, constant, depth, constant);
        var parameters = new Climate.ParameterList<>(List.of(
                Pair.of(Climate.parameters(0,0,0,0,-1,0,0),"above"),
                Pair.of(Climate.parameters(0,0,0,0,1,0,0),"below")));
        var manager = new BiomeManager<>(new MultiNoiseBiomeSource<>(parameters,climate),BiomeManager.obfuscateSeed(42));
        if (!manager.getBiome(0,16,0).equals("above") || !manager.getBiome(0,-16,0).equals("below")) {
            throw new AssertionError("3D biome query");
        }
        var layer = new DensityTypes().register(id,Layer.class,Codec.INT.fieldOf("top").xmap(Layer::new,Layer::top))
                .build().reload(42,WorldgenRandom.Algorithm.LEGACY,List.of(),List.of(new DensityLibrary.Source(id,
                        "region",JsonParser.parseString("{\"type\":\"example:layer\",\"top\":3}")))).get(id);
        var destination = new MemoryRegion<>(new HeightRange(0,16),0,0,1,1,List.of("air","stone","marker"));
        var terrain = new ChunkTerrainBuilder<>(layer,Aquifer.createDisabled(Aquifer.FluidPicker.global(0,-10)),
                new ChunkTerrainBuilder.Palette<>("air","air","air","stone","stone"::equals,s -> false),
                (x,y,z) -> "plain",ctx -> null);
        var template = new StructureTemplate<>(List.of(new StructureTemplate.Block<>(new Feature.Pos(0,0,0),"marker")),List.of());
        var entry = new StructureSet.Entry<String,String>("marker",1,0,false,
                ctx -> List.of(template.piece(new Feature.Pos(4,ctx.column().apply(4,4).height(true),4),0,false)),List.of());
        var session = new WorldgenPipeline<>(42,destination,(x,y,z) -> "plain",terrain,(x,z) -> List.of(),
                List.of(new StructureSet<>(StructurePlacement.origin(),List.of(entry))),
                new FeatureSorter<>(List.of(new FeatureSorter.Step<>("plain",0,List.of(single)))));
        session.request(List.of(new Chunk(0,0)),Stage.FEATURES);
        if (!destination.get(4,3,4).equals("marker") || !destination.get(4,2,4).equals("stone")
                || !destination.get(4,4,4).equals("air") || !destination.get(1,2,1).equals("stone"))
            throw new AssertionError("Region generation");
        System.out.println("Worldgen external mod verified");
    }
}

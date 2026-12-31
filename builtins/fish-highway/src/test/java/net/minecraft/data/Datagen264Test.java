package net.minecraft.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.BlockModelGenerators.Variant;
import java.util.Map;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.ModelProvider;
import net.minecraft.client.data.models.model.*;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.blockstates.PropertyValueList;
import net.minecraft.client.renderer.block.dispatch.multipart.Condition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.data.metadata.PackMetadataGenerator;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.util.InclusiveRange;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.timeline.Timeline;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;
import net.neoforged.neoforge.common.data.JsonCodecProvider;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.common.data.SoundDefinitionsProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;
import org.moddedmite.fishloader.builtin.highway.game.datagen.RegistryGathererState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;
import static org.junit.jupiter.api.Assertions.*;

class Datagen264Test {
    @TempDir Path dir;

    @org.junit.jupiter.api.BeforeAll static void initialize() {
        org.moddedmite.fishloader.api.event.ModEvents.initialize(List.of("demo"));
    }

    // These template fixtures don't bootstrap game registries or own any registered objects.
    private abstract static class TemplateProvider extends ModelProvider {
        TemplateProvider(PackOutput output) { super(output); }

        @Override protected Stream<? extends Holder<net.minecraft.Block>> getKnownBlocks() { return Stream.empty(); }
        @Override protected Stream<? extends Holder<net.minecraft.Item>> getKnownItems() { return Stream.empty(); }
    }

    @Test void stateKeysSortByPropertyName() {
        var lit = BooleanProperty.create("lit");
        var powered = BooleanProperty.create("powered");
        var first = PropertyValueList.EMPTY.extend(powered.value(false));
        assertEquals("lit=true,powered=false", first.extend(PropertyValueList.of(lit.value(true))).getKey());
        assertEquals("powered=false", first.getKey());
    }

    @Test void multipartConditionsUsePropertyNamesAndCodec() {
        var lit = BooleanProperty.create("lit");
        var powered = BooleanProperty.create("powered");
        var condition = new ConditionBuilder().term(lit, true, false, true).negatedTerm(powered, false).build();
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var json = Condition.CODEC.encodeStart(ops, condition).getOrThrow();
        assertEquals(JsonParser.parseString("""
                {"lit":"false|true","powered":"!false"}
                """), json);
        assertEquals(condition, Condition.CODEC.parse(ops, json).getOrThrow());
        var on = BlockModelGenerators.condition(lit, true);
        var off = BlockModelGenerators.condition().negatedTerm(powered, true);
        for (var combined : List.of(BlockModelGenerators.or(on, off), BlockModelGenerators.and(on, off))) {
            var encoded = Condition.CODEC.encodeStart(ops, combined).getOrThrow();
            assertEquals(combined, Condition.CODEC.parse(ops, encoded).getOrThrow());
        }
        assertThrows(IllegalArgumentException.class, () -> new ConditionBuilder().term(lit, true).term(lit, false).build());
        assertTrue(Condition.CODEC.parse(ops, JsonParser.parseString("{}")).error().isPresent());
    }

    @Test void modelSlotsAndSharedOutput() throws IOException {
        var output = new PackOutput(dir).withModId("demo");
        var id = Identifier.parse("demo:block/window");
        var plain = new Material(id);
        var glass = plain.withForceTranslucent(true);
        var mapping = TextureMapping.cube(plain).putForced(TextureSlot.PARTICLE, glass);
        assertSame(plain, mapping.get(TextureSlot.NORTH));
        assertThrows(IllegalStateException.class, () -> mapping.get(TextureSlot.LAYER0));
        var provider = new TemplateProvider(output) {
            protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
                assertSame(blocks.modelOutput, items.modelOutput);
                ModelTemplates.create("demo:panel", TextureSlot.NORTH).create(id, mapping, blocks.modelOutput);
            }
        };
        provider.run(CachedOutput.NO_CACHE).join();
        var model = JsonParser.parseString(Files.readString(dir.resolve("assets/demo/models/block/window.json"))).getAsJsonObject();
        assertEquals("demo:block/panel", model.get("parent").getAsString());
        var textures = model.getAsJsonObject("textures");
        assertEquals(id.toString(), textures.get("north").getAsString());
        assertEquals(glass, Material.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, textures.get("particle")).getOrThrow());
        assertThrows(IllegalStateException.class, () -> new TemplateProvider(output) {
            protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
                blocks.modelOutput.accept(id, () -> { throw new AssertionError("Premature model evaluation"); });
                ModelTemplates.CUBE_ALL.create(id, mapping, items.modelOutput);
            }
        }.run(CachedOutput.NO_CACHE));
    }

    private record Ref(Holder<String> target) {}

    @Test void rejectsUndeclaredRegistriesAndUnboundReferences() {
        var state = new RegistryGathererState();
        var entries = state.view("demo");
        assertThrows(IllegalArgumentException.class, () -> entries.add(Registries.ITEM, ctx -> {}));
        var unknown = ResourceKey.<String>createRegistryKey(Identifier.parse("demo:unknown"));
        assertThrows(IllegalArgumentException.class, () -> entries.add(unknown, ctx -> {}));
        var missing = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse("demo:missing"));
        entries.add(Registries.WORLD_CLOCK, ctx -> ctx.lookup(Registries.WORLD_CLOCK).getOrThrow(missing));
        assertThrows(IllegalStateException.class, state::build);
    }

    @Test void gatherForDoesNotExpandTheDefaultNamespace() throws IOException {
        var state = new RegistryGathererState();
        var event = new GatherDataRegistryEntriesEvent(new net.neoforged.fml.ModContainer("demo"), state.view("demo"));
        assertEquals("demo", event.getModContainer().getModId());
        var key = Registries.WORLD_CLOCK;
        var foreign = ResourceKey.create(key, Identifier.parse("other:foreign"));
        var hidden = ResourceKey.create(key, Identifier.parse("other:hidden"));
        var own = ResourceKey.create(key, Identifier.parse("demo:own"));
        event.gatherFor("other").add(key, ctx -> ctx.register(foreign, new WorldClock(), NeoForgeConditions.always()));
        event.add(key, ctx -> {
            ctx.register(hidden, new WorldClock());
            ctx.register(own, new WorldClock());
        });
        var lookup = state.build();
        assertTrue(lookup.lookupOrThrow(key).get(hidden).isPresent());
        var gen = new DataGenerator.Uncached(dir, "demo");
        gen.getPackGenerator(true, "demo-global").addProvider(pack ->
                state.createProvider("demo", pack, CompletableFuture.completedFuture(lookup)));
        gen.run();
        assertTrue(Files.readString(dir.resolve("data/other/world_clock/foreign.json")).contains("neoforge:conditions"));
        assertFalse(Files.exists(dir.resolve("data/other/world_clock/hidden.json")));
        assertTrue(Files.exists(dir.resolve("data/demo/world_clock/own.json")));
    }

    @Test void gatherRegistryEntriesChainingBuiltinsAndHeadlessTimeline() throws IOException {
        var clockA = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse("demo:a"));
        var clockB = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse("demo:b"));
        var clockKey = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse("demo:day"));
        var timelineKey = ResourceKey.create(Registries.TIMELINE, Identifier.parse("demo:sun"));
        var dimTypeKey = ResourceKey.create(WorldgenRegistries.DIMENSION_TYPE.key(), Identifier.parse("demo:sky"));
        var dmgKey = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.parse("demo:frost"));
        if (NeoForgeRegistries.BIOME_MODIFIER_SERIALIZERS.size() == 0) BiomeModifiers.bootstrap();
        var modKey = ResourceKey.create(NeoForgeRegistries.Keys.BIOME_MODIFIERS, Identifier.parse("demo:edit"));

        var state = new RegistryGathererState();
        var event = new GatherDataRegistryEntriesEvent(new net.neoforged.fml.ModContainer("demo"), state.view("demo"));
        event.add(Registries.WORLD_CLOCK, ctx -> ctx.register(clockA, new WorldClock()))
                .add(Registries.WORLD_CLOCK, ctx -> ctx.register(clockB, new WorldClock()));
        event.add(Registries.WORLD_CLOCK, ctx -> ctx.register(clockKey, new WorldClock()));
        event.add(Registries.TIMELINE, ctx -> ctx.register(timelineKey,
                Timeline.builder(ctx.lookup(Registries.WORLD_CLOCK).getOrThrow(clockKey))
                        .setPeriodTicks(24000)
                        .addTrack(EnvironmentAttributes.SUN_ANGLE, track -> track.addKeyframe(0, 0f).addKeyframe(12000, 180f))
                        .build()));
        event.add(WorldgenRegistries.DIMENSION_TYPE.key(), ctx -> ctx.register(dimTypeKey,
                DimensionType.builder(0, 256)
                        .defaultClock(clockKey.identifier())
                        .timeline(timelineKey.identifier())
                        .build()));
        event.add(Registries.DAMAGE_TYPE, ctx -> ctx.register(dmgKey, new DamageType("frost", 0.1f), NeoForgeConditions.always()));
        event.add(NeoForgeRegistries.Keys.BIOME_MODIFIERS, ctx -> ctx.register(modKey,
                new BiomeModifiers.AddCarversBiomeModifier(net.minecraft.core.HolderSet.empty(), net.minecraft.core.HolderSet.empty())));

        var lookup = state.build();
        var out = new PackOutput(dir.resolve("out")).withModId("demo");
        var gen = new DataGenerator.Uncached(out.getOutputFolder(), "demo");
        gen.getPackGenerator(true, "demo/server").addProvider(pack -> state.createProvider("demo", out, CompletableFuture.completedFuture(lookup)));
        gen.run();

        assertTrue(Files.exists(out.getOutputFolder().resolve("data/demo/world_clock/a.json")));
        assertTrue(Files.exists(out.getOutputFolder().resolve("data/demo/world_clock/b.json")));
        assertTrue(Files.exists(out.getOutputFolder().resolve("data/demo/world_clock/day.json")));
        assertTrue(Files.exists(out.getOutputFolder().resolve("data/demo/timeline/sun.json")));
        assertTrue(Files.exists(out.getOutputFolder().resolve("data/demo/dimension_type/sky.json")));
        assertTrue(Files.exists(out.getOutputFolder().resolve("data/demo/damage_type/frost.json")));
        assertTrue(Files.exists(out.getOutputFolder().resolve("data/demo/neoforge/biome_modifier/edit.json")));
        var timelineJson = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("data/demo/timeline/sun.json"))).getAsJsonObject();
        assertEquals("demo:day", timelineJson.get("clock").getAsString());
        assertTrue(timelineJson.getAsJsonObject("tracks").has("minecraft:visual/sun_angle"));
        var dmgJson = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("data/demo/damage_type/frost.json"))).getAsJsonObject();
        assertTrue(dmgJson.has("neoforge:conditions"));
    }

    @Test void dimensionTypeAndTimelineCrossReferenceValidation() {
        var clockKey = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse("demo:missing_clock"));
        var timelineKey = ResourceKey.create(Registries.TIMELINE, Identifier.parse("demo:missing_tl"));
        var dimTypeKey = ResourceKey.create(WorldgenRegistries.DIMENSION_TYPE.key(), Identifier.parse("demo:bad_dim"));

        var state = new RegistryGathererState();
        var event = new GatherDataRegistryEntriesEvent(new net.neoforged.fml.ModContainer("demo"), state.view("demo"));
        event.add(WorldgenRegistries.DIMENSION_TYPE.key(), ctx -> ctx.register(dimTypeKey,
                DimensionType.builder(0, 256)
                        .defaultClock(clockKey.identifier())
                        .timeline(timelineKey.identifier())
                        .build()));
        var lookup = state.build();
        var out = new PackOutput(dir.resolve("bad-dim")).withModId("demo");
        var gen = new DataGenerator.Uncached(out.getOutputFolder(), "demo");
        gen.getPackGenerator(true, "demo/server").addProvider(pack -> state.createProvider("demo", out, CompletableFuture.completedFuture(lookup)));
        var err = assertThrows(IllegalStateException.class, () -> org.moddedmite.fishloader.builtin.highway.game.datagen.WorkerOutput.runValidated(gen, new net.neoforged.neoforge.common.data.ExistingFileHelper(List.of())));
        assertTrue(err.getMessage().contains("$.default_clock"), err.getMessage());
        assertTrue(err.getMessage().contains("$.timelines[0]"), err.getMessage());
    }

    @Test void subpackInheritsParentAndWritesOnlyOwnEntriesWithPackMetadata() throws IOException {
        var clockKey = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse("demo:main_clock"));
        var subClockKey = ResourceKey.create(Registries.WORLD_CLOCK, Identifier.parse("demo:sub_clock"));
        var subTimelineKey = ResourceKey.create(Registries.TIMELINE, Identifier.parse("demo:sub_tl"));

        var mainState = new RegistryGathererState();
        mainState.view("demo").add(Registries.WORLD_CLOCK, ctx -> ctx.register(clockKey, new WorldClock()));
        var mainLookup = mainState.build();

        var rootOut = new PackOutput(dir.resolve("subpack-root")).withModId("demo");
        var gen = new DataGenerator.Uncached(rootOut.getOutputFolder(), "demo");
        gen.getPackGenerator(true, "demo/server").addProvider(pack -> mainState.createProvider("demo", rootOut, CompletableFuture.completedFuture(mainLookup)));


        try (var config = new net.neoforged.neoforge.data.event.DataGeneratorConfig(Set.of("demo"),
                rootOut.getOutputFolder(), List.of(), CompletableFuture.completedFuture(mainLookup),
                false, false, false, true, gen, List.of(), sink -> {})) {
            var event = new GatherDataEvent.Server(new net.neoforged.fml.ModContainer("demo"), gen, "demo", gen.getPackGenerator(true, "demo-global"), config);
            var sub = event.subpack("data/demo/datapacks/extra", gatherer ->
                    gatherer.add(Registries.WORLD_CLOCK, ctx -> ctx.register(subClockKey, new WorldClock()))
                            .add(Registries.TIMELINE, ctx -> ctx.register(subTimelineKey,
                            Timeline.builder(ctx.lookup(Registries.WORLD_CLOCK).getOrThrow(clockKey)).build())));
            var versions = new MetadataSectionType<>("pack", PackFormat.packCodec(PackType.SERVER_DATA).codec());
            var range = PackFormat.of(129).minorRange();
            var overlays = new OverlayMetadataSection(List.of(new OverlayMetadataSection.OverlayEntry(range, "overlay_129")));
            sub.addProvider(out -> new PackMetadataGenerator(out).add(versions, range)
                    .add(OverlayMetadataSection.SERVER_TYPE, overlays));

            // Subpack lookup sees both main and subpack entries.
            var merged = sub.registries().join();
            assertTrue(merged.lookupOrThrow(Registries.WORLD_CLOCK).get(clockKey).isPresent());
            assertTrue(merged.lookupOrThrow(Registries.WORLD_CLOCK).get(subClockKey).isPresent());
            assertTrue(mainLookup.lookupOrThrow(Registries.WORLD_CLOCK).get(subClockKey).isEmpty());
            assertTrue(merged.lookupOrThrow(Registries.TIMELINE).get(subTimelineKey).isPresent());

            gen.run();

            Path subRoot = rootOut.getOutputFolder().resolve("data/demo/datapacks/extra");
            assertTrue(Files.exists(rootOut.getOutputFolder().resolve("data/demo/world_clock/main_clock.json")));
            assertTrue(Files.exists(subRoot.resolve("data/demo/timeline/sub_tl.json")));
            assertTrue(Files.exists(subRoot.resolve("data/demo/world_clock/sub_clock.json")));
            assertFalse(Files.exists(subRoot.resolve("data/demo/world_clock/main_clock.json")));
            var mcmeta = JsonParser.parseString(Files.readString(subRoot.resolve("pack.mcmeta"))).getAsJsonObject();
            var ops = com.mojang.serialization.JsonOps.INSTANCE;
            assertEquals(range, versions.codec().parse(ops, mcmeta.get("pack")).getOrThrow());
            assertEquals(overlays, OverlayMetadataSection.SERVER_TYPE.codec().parse(ops, mcmeta.get("overlays")).getOrThrow());
        }
    }

    @Test void jsonCodecProviderEncodesHoldersConditionsAndRejectsDuplicates() throws IOException {
        var namesKey = ResourceKey.<String>createRegistryKey(Identifier.parse("demo:names"));
        var targetKey = ResourceKey.create(namesKey, Identifier.parse("demo:one"));
        var refCodec = RecordCodecBuilder.<Ref>create(i -> i.group(
                RegistryFixedCodec.create(namesKey).fieldOf("target").forGetter(Ref::target)).apply(i, Ref::new));

        var lookup = new net.minecraft.core.RegistrySetBuilder()
                .add(namesKey, ctx -> ctx.register(targetKey, "One")).build(HolderLookup.Provider.EMPTY);

        var out = new PackOutput(dir.resolve("codec")).withModId("demo");
        var gen = new DataGenerator.Uncached(out.getOutputFolder(), "demo");
        gen.getPackGenerator(true, "demo/server").addProvider(pack -> new JsonCodecProvider<>(pack, PackOutput.Target.DATA_PACK, "refs", refCodec,
                CompletableFuture.completedFuture(lookup)) {
            @Override
            protected void gather() {
                var holder = registries.lookupOrThrow(namesKey).getOrThrow(targetKey);
                unconditional(Identifier.parse("demo:plain"), new Ref(holder));
                conditionally(Identifier.parse("demo:guarded"), b -> b.withCarrier(new Ref(holder))
                        .addCondition(NeoForgeConditions.always()));
            }
        });
        gen.run();

        var plain = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("data/demo/refs/plain.json"))).getAsJsonObject();
        assertEquals("demo:one", plain.get("target").getAsString());
        var guarded = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("data/demo/refs/guarded.json"))).getAsJsonObject();
        assertTrue(guarded.has("neoforge:conditions"));
        assertEquals("demo:one", guarded.get("target").getAsString());

        var dupGen = new DataGenerator.Uncached(dir.resolve("codec-dup"), "demo");
        dupGen.getPackGenerator(true, "demo/server").addProvider(pack -> new JsonCodecProvider<>(pack, PackOutput.Target.DATA_PACK, "refs", Codec.INT,
                CompletableFuture.completedFuture(HolderLookup.Provider.EMPTY)) {
            @Override
            protected void gather() {
                unconditional(Identifier.parse("demo:same"), 1);
                unconditional(Identifier.parse("demo:same"), 2);
            }
        });
        assertInstanceOf(IllegalArgumentException.class, assertThrows(java.util.concurrent.CompletionException.class, dupGen::run).getCause());
    }

    @Test void soundDefinitionEncodingAndFailures() throws IOException {
        var output = new PackOutput(dir).withModId("demo");
        var file = dir.resolve("assets/demo/sounds.json");
        new SoundDefinitionsProvider(output) {
            public void registerSounds() {}
        }.run(CachedOutput.NO_CACHE).join();
        assertFalse(Files.exists(file));
        new SoundDefinitionsProvider(output) {
            public void registerSounds() {
                add("other:bell", definition().replace(true).with(sound("minecraft:bell"),
                        sound("other:hit").attenuationDistance(24).stream().preload().volume(0.5).pitch(2.0),
                        sound("missing:alias", net.neoforged.neoforge.common.data.SoundDefinition.SoundType.EVENT)));
            }
        }.run(CachedOutput.NO_CACHE).join();
        assertEquals(JsonParser.parseString("""
                {"bell":{"replace":true,"sounds":["bell",
                    {"name":"other:hit","attenuation_distance":24,"stream":true,"preload":true,"volume":0.5,"pitch":2.0},
                    {"name":"missing:alias","type":"event"}]}}
                """), JsonParser.parseString(Files.readString(file)));
        assertThrows(IllegalStateException.class, () -> new SoundDefinitionsProvider(output) {
            public void registerSounds() {
                add("first:bell", definition().with(sound("bell")));
                add("second:bell", definition().with(sound("bell")));
            }
        }.run(CachedOutput.NO_CACHE));
        assertThrows(IllegalStateException.class, () -> new SoundDefinitionsProvider(output) {
            public void registerSounds() { add("empty", definition()); }
        }.run(CachedOutput.NO_CACHE));
    }

    @Test void dxHelpersForLanguageSoundAndBlockModels() throws IOException {
        var out = new PackOutput(dir.resolve("dx")).withModId("demo");
        var files = new net.neoforged.neoforge.common.data.ExistingFileHelper(List.of(out.getOutputFolder()));
        var gen = new DataGenerator.Uncached(out.getOutputFolder(), "demo");
        files.useRegistration(ConditionalDataTest.itemAndBlockLookup(
                Identifier.parse("demo:pillar"), Identifier.parse("demo:flower"), Identifier.parse("demo:furnace"),
                Identifier.parse("demo:slab"), Identifier.parse("demo:stairs")), "demo"::equals);
        // Seed placeholder textures inside out root so ExistingFileHelper passes.
        for (String rel : List.of(
                "assets/demo/textures/block/end.png",
                "assets/demo/textures/block/side.png",
                "assets/demo/textures/block/top.png",
                "assets/demo/textures/block/bottom.png",
                "assets/demo/textures/block/front.png",
                "assets/demo/textures/block/flower.png")) {
            Path p = out.getOutputFolder().resolve(rel);
            Files.createDirectories(p.getParent());
            Files.write(p, new byte[]{1});
        }
        gen.getPackGenerator(true, "demo/client").addProvider(pack -> new LanguageProvider(out, "en_us") {
            @Override
            protected void addTranslations() {
                add("block.demo.pillar", "Pillar");
                addBiome(ResourceKey.create(Registries.BIOME, Identifier.parse("demo:meadow")), "Meadow");
                addKey(ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse("demo:sharp")), "enchantment", "Sharp");
                add("subtitles.demo.chime", "Chime");
                var custom = ResourceKey.<String>createRegistryKey(Identifier.parse("demo:shop/groups"));
                add(net.minecraft.tags.TagKey.create(custom, Identifier.parse("demo:metal/copper")), "Copper");
                var config = new net.neoforged.neoforge.common.ModConfigSpec.Builder();
                addConfigValue(config.comment("Rate").translation("demo.speed").define("speed", true), "Speed");
                addConfigValue(config.define("hidden", false), "Hidden");
                addTag(() -> net.minecraft.tags.TagKey.create(Registries.ITEM, Identifier.parse("demo:tools/axes")), "Axes");
                addConfigCategory("demo.drive", "Motor", "Edit", "Settings");
            }
        });
        gen.getPackGenerator(true, "demo/client").addProvider(pack -> new SoundDefinitionsProvider(out) {
            @Override
            public void registerSounds() {
                add("chime", definition()
                        .subtitle("subtitles.demo.chime")
                        .with(sound(Identifier.parse("demo:chime")).weight(3).volume(0.7f).pitch(1.2f)));
            }
        });
        gen.getPackGenerator(true, "demo/client").addProvider(pack -> new TemplateProvider(out) {
            @Override
            protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
                var output = blocks.modelOutput;
                var side = new Material(Identifier.parse("demo:block/side"));
                var top = new Material(Identifier.parse("demo:block/top"));
                var bottom = new Material(Identifier.parse("demo:block/bottom"));
                var column = TextureMapping.column(side, new Material(Identifier.parse("demo:block/end")));
                var pillar = ModelTemplates.CUBE_COLUMN.create(Identifier.parse("demo:block/pillar"), column, output);
                var horizontal = ModelTemplates.CUBE_COLUMN_HORIZONTAL.create(pillar.withSuffix("_horizontal"), column, output);
                blocks.variants(Identifier.parse("demo:pillar"), Map.of("axis=y", new Variant(pillar, 0),
                        "axis=x", new Variant(horizontal, 90, 90, false), "axis=z", new Variant(horizontal, 90, 0, false)));
                var flower = Identifier.parse("demo:block/flower");
                ModelTemplates.CROSS.create(flower, TextureMapping.cross(new Material(flower)), output);
                var textures = new TextureMapping().put(TextureSlot.SIDE, side).put(TextureSlot.TOP, top).put(TextureSlot.BOTTOM, bottom);
                ModelTemplates.CUBE_ORIENTABLE_TOP_BOTTOM.create(Identifier.parse("demo:block/furnace"),
                        textures.copyAndUpdate(TextureSlot.FRONT, new Material(Identifier.parse("demo:block/front"))), output);
                ModelTemplates.SLAB_BOTTOM.create(Identifier.parse("demo:block/slab"), textures, output);
                ModelTemplates.SLAB_TOP.create(Identifier.parse("demo:block/slab_top"), textures, output);
                var straight = ModelTemplates.STAIRS_STRAIGHT.create(Identifier.parse("demo:block/stairs"), textures, output);
                var inner = ModelTemplates.STAIRS_INNER.create(straight.withSuffix("_inner"), textures, output);
                var outer = ModelTemplates.STAIRS_OUTER.create(straight.withSuffix("_outer"), textures, output);
                var rows = new java.util.LinkedHashMap<String, Variant>();
                var facings = List.of("east", "south", "west", "north");
                for (var facing : facings) for (var half : List.of("bottom", "top")) {
                    for (var shape : List.of("straight", "outer_right", "outer_left", "inner_right", "inner_left")) {
                        boolean upper = half.equals("top");
                        int offset = upper ? (shape.endsWith("right") ? 90 : 0) : (shape.endsWith("left") ? 270 : 0);
                        int y = (facings.indexOf(facing) * 90 + offset) % 360;
                        var model = shape.startsWith("outer") ? outer : shape.startsWith("inner") ? inner : straight;
                        rows.put("facing=" + facing + ",half=" + half + ",shape=" + shape,
                                new Variant(model, upper ? 180 : 0, y, upper || y != 0));
                    }
                }
                blocks.variants(Identifier.parse("demo:stairs"), rows);
            }
        });
        org.moddedmite.fishloader.builtin.highway.game.datagen.WorkerOutput.runValidated(gen, files);

        var lang = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("assets/demo/lang/en_us.json"))).getAsJsonObject();
        assertEquals("Pillar", lang.get("block.demo.pillar").getAsString());
        assertEquals("Meadow", lang.get("biome.demo.meadow").getAsString());
        assertEquals("Sharp", lang.get("enchantment.demo.sharp").getAsString());
        assertEquals("Copper", lang.get("tag.demo.shop.groups.demo.metal.copper").getAsString());
        assertEquals("Speed", lang.get("demo.speed").getAsString());
        assertEquals("Rate", lang.get("demo.speed.tooltip").getAsString());
        assertFalse(lang.has("hidden"));
        assertEquals("Chime", lang.get("subtitles.demo.chime").getAsString());
        assertEquals("Axes", lang.get("tag.item.demo.tools.axes").getAsString());
        assertEquals("Settings", lang.get("demo.drive.tooltip").getAsString());

        var sounds = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("assets/demo/sounds.json"))).getAsJsonObject();
        assertEquals(3, sounds.getAsJsonObject("chime").getAsJsonArray("sounds").get(0).getAsJsonObject().get("weight").getAsInt());

        for (var name : List.of("pillar", "pillar_horizontal", "flower", "furnace", "slab", "slab_top", "stairs", "stairs_inner", "stairs_outer"))
            assertTrue(Files.isRegularFile(out.getOutputFolder().resolve("assets/demo/models/block/" + name + ".json")), name);
        var pillarState = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("assets/demo/blockstates/pillar.json"))).getAsJsonObject();
        assertEquals(90, pillarState.getAsJsonObject("variants").getAsJsonObject("axis=x").get("x").getAsInt());
        assertEquals(90, pillarState.getAsJsonObject("variants").getAsJsonObject("axis=x").get("y").getAsInt());

        var stairsState = JsonParser.parseString(Files.readString(out.getOutputFolder().resolve("assets/demo/blockstates/stairs.json"))).getAsJsonObject();
        var topNorth = stairsState.getAsJsonObject("variants").getAsJsonObject("facing=north,half=top,shape=straight");
        assertEquals(180, topNorth.get("x").getAsInt());
        assertEquals(270, topNorth.get("y").getAsInt());
        assertTrue(topNorth.get("uvlock").getAsBoolean());
        assertEquals(40, stairsState.getAsJsonObject("variants").size());
    }
}

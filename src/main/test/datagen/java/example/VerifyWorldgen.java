package example;

import java.nio.file.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.level.levelgen.feature.stateproviders.CopyPropertiesProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks;
import java.util.*;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import net.minecraft.resources.Identifier;
import static org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import static example.WorldgenData.id;

public final class VerifyWorldgen {
    private static void writePost(Path file, int index) throws java.io.IOException {
        try (var out = new java.io.DataOutputStream(new java.util.zip.GZIPOutputStream(Files.newOutputStream(file)))) {
            out.writeByte(10);
            out.writeUTF("");
            vector(out,"size",2);
            out.writeByte(9);
            out.writeUTF("palette");
            out.writeByte(10);
            out.writeInt(2);
            for (String state : List.of("example:leaf","example:rock")) {
                out.writeByte(8);
                out.writeUTF("Name");
                out.writeUTF(state);
                if (index==-1) {
                    out.writeByte(10);
                    out.writeUTF("Properties");
                    out.writeByte(8);
                    out.writeUTF("facing");
                    out.writeUTF("east");
                    out.writeByte(0);
                }
                out.writeByte(0);
            }
            out.writeByte(9);
            out.writeUTF("blocks");
            out.writeByte(10);
            out.writeInt(2);
            for (int y=0;y<2;y++) {
                vector(out,"pos",y);
                out.writeByte(3);
                out.writeUTF("state");
                out.writeInt(y == 0 ? Math.max(index,0) : 1);
                out.writeByte(0);
            }
            out.writeByte(0);
        }
    }

    private static void vector(java.io.DataOutputStream out, String name, int y) throws java.io.IOException {
        out.writeByte(9);
        out.writeUTF(name);
        out.writeByte(3);
        out.writeInt(3);
        int extent = name.equals("size") ? 1 : 0;
        out.writeInt(extent);
        out.writeInt(y);
        out.writeInt(extent);
    }

    private static void checkMissingCodec(String category, String json) {
        var node = new Node(com.google.gson.JsonParser.parseString(json));
        var saved = new WorldgenPacks.SavedPack(Map.of(BLOCK_STATE_PROVIDER.key().identifier(),
                Map.of(id("missing"), node)), Map.of(), Map.of());
        var types = new org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes<>();
        if (!WorldgenPacks.findMissingCodec(saved, types).orElseThrow().equals(category + " example:missing"))
            throw new AssertionError("Missing " + category + " not diagnosed");
    }

    private static void checkProviders(WorldgenPacks.Snapshot<String> snapshot, boolean air) {
        var registry = snapshot.lookup().registryOrThrow(BLOCK_STATE_PROVIDER.key());
        var source = registry.getValueOrThrow(id("stone"));
        if (!(source instanceof SimpleStateProvider simple) || simple.state().isAir() != air
                || !(registry.getValueOrThrow(id("copy_stone")) instanceof CopyPropertiesProvider copy)
                || copy.source().value() != source)
            throw new AssertionError("Provider was not bound to its terrain snapshot");
    }

    public static void main(String[] args) throws Exception {
        org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap.beginDataGeneration(() ->
                SymmetricPair.register(org.moddedmite.fishloader.api.event.ModEvents.get("highway_example")));
        Path root = Path.of(args[0]);
        var packs = PackCheck.packs();
        var algorithm = WorldgenRandom.Algorithm.XOROSHIRO;
        var original = packs.reload(123,algorithm,List.of(root));
        checkProviders(original, false);
        var captured = packs.capture(List.of(new WorldgenPacks.Pack("generated", root.resolve("data"), 0)), id("basin"));
        var saved = WorldgenPacks.SavedPack.CODEC.encodeStart(JsonOps.INSTANCE, captured).getOrThrow();
        if (!(captured.get(BLOCK_STATE_PROVIDER, id("copy_stone")) instanceof CopyPropertiesProvider copy)
                || !(copy.source().value() instanceof SimpleStateProvider))
            throw new AssertionError("Saved provider reference not bound");
        checkMissingCodec("block state provider", """
                {"type":"minecraft:rotated","state":{"type":"example:missing"}}
                """);
        checkMissingCodec("block predicate", """
                {"type":"minecraft:rule_based","rules":[{"then":"example:stone",
                 "if_true":{"type":"minecraft:not","predicate":{"type":"example:missing"}}}]}
                """);
        Path save = Files.createTempDirectory("fish-dimension-check");
        try {
            var layouts = new HashMap<Identifier,DimensionManifest.Layout>();
            var stems = original.lookup().registryOrThrow(LEVEL_STEM.key());
            for (var key : stems.keySet()) {
                var level = stems.getValueOrThrow(key);
                var type = original.lookup().registryOrThrow(DIMENSION_TYPE.key()).getValueOrThrow(level.type());
                var range = new HeightRange(type.minY(),type.height());
                var noise = level.generator() instanceof net.minecraft.world.level.dimension.LevelStem.Configured generator
                        ? original.settings(generator.settings()).heights() : range;
                layouts.put(key,new DimensionManifest.Layout(range,noise,type.logicalHeight(),type.hasSkyLight(),
                        type.hasCeiling(),range.minY(),level.generator().type().toString(),1,1,"0".repeat(64)));
            }
            var plan = DimensionManifest.plan(save,layouts,Set.of(),Identifier::parse);
            plan.commit();
            if (!plan.ids().equals(Map.of(id("basin"),2,id("ridge"),3)))
                throw new AssertionError("Generated dimension was not bound");
        } finally {
            Files.deleteIfExists(save.resolve("fish-dimensions.tsv"));
            Files.deleteIfExists(save);
        }
        // Emit only stems to verify diagnostics, then satisfy all links from an explicit pack root.
        var output = new net.minecraft.data.PackOutput(root.resolveSibling("dimension-links-test"));
        var stem = org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.LEVEL_STEM;
        var provider = new net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider(output,original.lookup(),Set.of("example"))
                .add(stem.key(),stem.codec());
        var incomplete = new net.minecraft.data.DataGenerator.Uncached(output.getOutputFolder(), "example");
        incomplete.getPackGenerator(true, "example/server").addProvider(pack -> provider);
        try {
            org.moddedmite.fishloader.builtin.highway.game.datagen.WorkerOutput.runValidated(incomplete, new net.neoforged.neoforge.common.data.ExistingFileHelper(List.of()));
            throw new AssertionError("Accepted missing dimension references");
        } catch (IllegalStateException expected) {
            for (var field : List.of("example/server/registry entries example:basin $.type",
                    "$.generator.settings","$.generator.biome_source.biome"))
                if (!expected.getMessage().contains(field)) throw expected;
        }
        var complete = new net.minecraft.data.DataGenerator.Uncached(output.getOutputFolder(), "example");
        complete.getPackGenerator(true, "example/server").addProvider(pack -> provider);
        org.moddedmite.fishloader.builtin.highway.game.datagen.WorkerOutput.runValidated(complete, new net.neoforged.neoforge.common.data.ExistingFileHelper(List.of(root)));
        PackCheck.verify(original);
        var terrain = original.settings(id("test"));
        Path override = Files.createTempDirectory("fish-override");
        Path stone = override.resolve("data/example/worldgen/block_state_provider/stone.json");
        Files.createDirectories(stone.getParent());
        try {
            Files.writeString(stone, """
                    {"type":"minecraft:copy_properties","source":"example:missing"}
                    """);
            try {
                packs.reload(123, algorithm, List.of(root, override));
                throw new AssertionError("Accepted missing state provider");
            } catch (IllegalArgumentException expected) {
                if (!expected.getMessage().contains("stone.json") || packs.current() != original) throw expected;
            }
            Files.writeString(stone, """
                    {"id":"minecraft:air"}
                    """);
            var changed = PackCheck.packs().reload(123, algorithm, List.of(root, override));
            checkProviders(changed, true);
            checkProviders(original, false);
            checkProviders(packs.restore(123, algorithm,
                    WorldgenPacks.SavedPack.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow()), false);
        } finally {
            Files.deleteIfExists(stone);
            Files.deleteIfExists(stone.getParent());
        }
        Path wet = override.resolve("data/example/worldgen/noise_settings/wet.json");
        Files.createDirectories(wet.getParent());
        try {
            var json = Files.readString(root.resolve(override.relativize(wet)));
            for (String token : List.of("example:water","example:plain","vertical_gradient","example:at_height","fluid_level_spread")) {
                Files.writeString(wet,json.replace(token,"example:missing"));
                try {
                    packs.reload(123,algorithm,List.of(root,override));
                    throw new AssertionError("Accepted invalid terrain "+token);
                } catch (IllegalArgumentException expected) {
                    if (!expected.getMessage().contains("wet.json") || packs.current() != original) throw expected;
                }
            }
            var pending = PackCheck.wetSession(original,7);
            var changedJson = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
            changedJson.addProperty("sea_level",10);
            Files.writeString(wet,changedJson.toString());
            var changedWet = packs.reload(123,algorithm,List.of(root,override));
            PackCheck.wetSession(changedWet,10).run();
            pending.run();
        } finally {
            Files.deleteIfExists(wet);
            Files.deleteIfExists(wet.getParent());
        }
        Path post = override.resolve("data/example/structure/post.nbt");
        Path structure = override.resolve("data/example/worldgen/structure/post.json");
        Files.createDirectories(post.getParent());
        Files.createDirectories(structure.getParent());
        try {
            var config = com.google.gson.JsonParser.parseString(Files.readString(root.resolve(override.relativize(structure))))
                    .getAsJsonObject();
            config.addProperty("terrain_adaptation","beard_thin");
            Files.writeString(structure,config.toString());
            writePost(post,-1);
            var template = StructureTemplate.load((key,properties) -> key+"/"+properties.get("facing"),post);
            if (!template.blocks().getFirst().state().equals("example:leaf/east"))
                throw new AssertionError("Lost template properties");
            if (!StructureTemplate.processBlockInfos(template.blocks(),List.of((pos,state) -> null)).isEmpty())
                throw new AssertionError("Ignored processor deletion");
            writePost(post,0);
            var binary = packs.reload(123,algorithm,List.of(root,override));
            PackCheck.checkPaint(binary,"leaf",true);
            writePost(post,2);
            try {
                packs.reload(123,algorithm,List.of(root,override));
                throw new AssertionError("Accepted invalid NBT palette index");
            } catch (java.io.IOException expected) {
                if (!expected.getMessage().contains("post.nbt") || packs.current() != binary) throw expected;
            }
            PackCheck.checkPaint(binary,"leaf",true);
        } finally {
            Files.deleteIfExists(post);
            Files.deleteIfExists(post.getParent());
            Files.deleteIfExists(structure);
            Files.deleteIfExists(structure.getParent());
        }
        var beforeFailure = packs.reload(123,algorithm,List.of(root));
        Path pillar = override.resolve("data/example/worldgen/feature/pillar.json");
        Files.createDirectories(pillar.getParent());
        try {
            var data = com.google.gson.JsonParser.parseString(Files.readString(root.resolve(override.relativize(pillar))))
                    .getAsJsonObject();
            for (String key : List.of("type","state","height")) {
                var bad = data.deepCopy();
                if (key.equals("height")) bad.addProperty(key,0);
                else bad.addProperty(key,"example:missing");
                Files.writeString(pillar,bad.toString());
                try {
                    packs.reload(123,algorithm,List.of(root,override));
                    throw new AssertionError("Accepted invalid pillar "+key);
                } catch (IllegalArgumentException expected) {
                    if (!expected.getMessage().contains("pillar.json") || packs.current() != beforeFailure) throw expected;
                }
            }
        } finally {
            Files.deleteIfExists(pillar);
            Files.deleteIfExists(pillar.getParent());
        }
        Path placed = override.resolve("data/example/worldgen/placed_feature/pillar.json");
        Files.createDirectories(placed.getParent());
        try {
            var data = com.google.gson.JsonParser.parseString(Files.readString(root.resolve(override.relativize(placed))))
                    .getAsJsonObject();
            for (String key : List.of("type","distance")) {
                var bad = data.deepCopy();
                var pair = bad.getAsJsonArray("placement").get(1).getAsJsonObject();
                if (key.equals("distance")) pair.addProperty(key,0);
                else pair.addProperty(key,"example:missing");
                Files.writeString(placed,bad.toString());
                try {
                    packs.reload(123,algorithm,List.of(root,override));
                    throw new AssertionError("Accepted invalid modifier "+key);
                } catch (IllegalArgumentException expected) {
                    if (!expected.getMessage().contains("pillar.json") || packs.current() != beforeFailure) throw expected;
                }
            }
        } finally {
            Files.deleteIfExists(placed);
            Files.deleteIfExists(placed.getParent());
        }
        Path paint = override.resolve("data/example/worldgen/processor_list/paint.json");
        Files.createDirectories(paint.getParent());
        try {
            var data = com.google.gson.JsonParser.parseString(Files.readString(root.resolve(override.relativize(paint))))
                    .getAsJsonObject();
            for (String key : List.of("processor_type","from","min_y")) {
                var bad = data.deepCopy();
                bad.getAsJsonArray("processors").get(1).getAsJsonObject().addProperty(key,"example:missing");
                Files.writeString(paint,bad.toString());
                try {
                    packs.reload(123,algorithm,List.of(root,override));
                    throw new AssertionError("Accepted invalid processor "+key);
                } catch (IllegalArgumentException expected) {
                    if (!expected.getMessage().contains("paint.json") || packs.current() != beforeFailure) throw expected;
                }
            }
            data.getAsJsonArray("processors").get(1).getAsJsonObject().addProperty("min_y",5);
            Files.writeString(paint,data.toString());
            var changed = packs.reload(123,algorithm,List.of(root,override));
            PackCheck.checkPaint(changed,"log");
            PackCheck.checkPaint(beforeFailure,"marker");
            beforeFailure = changed;
        } finally {
            Files.deleteIfExists(paint);
            Files.deleteIfExists(paint.getParent());
        }
        Path biome = override.resolve("data/example/worldgen/biome/karst.json");
        Files.createDirectories(biome.getParent());
        try {
            Files.writeString(biome,"{\"features\":[],\"has_precipitation\":true,\"temperature\":0.8,\"downfall\":0.4,\"effects\":{\"water_color\":\"#3f76e4\"},\"carvers\":[\"example:absent\"]}");
            packs.reload(123,algorithm,List.of(root,override));
            throw new AssertionError("Accepted missing carver");
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains("example:absent") || packs.current() != beforeFailure) throw expected;
        } finally {
            Files.deleteIfExists(biome);
            Files.deleteIfExists(biome.getParent());
        }
        Path file = override.resolve("data/example/worldgen/density_function/terrain/base.json");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file,"-1");
            var changed = packs.reload(123,algorithm,List.of(root,override));
            if (changed.settings(id("test")).router().finalDensity().sampleValue(0,0,0) != -1
                    || terrain.router().finalDensity().sampleValue(0,0,0) != 1) throw new AssertionError("Isolation");
            Files.writeString(file,"\"example:missing\"");
            try {
                packs.reload(123,algorithm,List.of(root,override));
                throw new AssertionError("Accepted missing reference");
            } catch (IllegalArgumentException expected) {
                if (!expected.getMessage().contains("example:missing") || packs.current() != changed) throw expected;
            }
        } finally {
            Files.deleteIfExists(file);
            for (Path p = file.getParent(); p.startsWith(override); p = p.getParent()) Files.deleteIfExists(p);
        }
        System.out.println("Worldgen pack generation, decoration and reload verified");
    }
}

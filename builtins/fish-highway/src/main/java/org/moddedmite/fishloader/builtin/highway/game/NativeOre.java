package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.FishLoader;
import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** R196 decorator adapter for the simple ore subset of Fish placed features. */
record NativeOre(Identifier id, int block, int target, int size, int count, int min, int max) {
    static final class Loader {
        private final Map<Identifier,JsonObject> placed = read("worldgen/placed_feature");
        private final Map<Identifier,JsonObject> features = read("worldgen/feature");
        private final Map<Identifier,NativeOre> cache = new HashMap<>();
        Loader() throws IOException {}
        private static Map<Identifier,JsonObject> read(String path) throws IOException {
            var result = new HashMap<Identifier,JsonObject>();
            for (var mod : FishLoader.dataRoots().entrySet()) for (var root : mod.getValue())
                DataFiles.read(mod.getKey(), root, path, (id, origin, json) -> result.put(id,json),
                        DataFiles.conditions(true), null, (id, origin) -> result.remove(id));
            return result;
        }
        NativeOre get(Identifier key) {
            try { return cache.computeIfAbsent(key, this::decode); }
            catch (RuntimeException e) { throw new IllegalArgumentException("Invalid MITE placed ore " + key, e); }
        }
        private static Identifier id(JsonObject o, String key) { return Identifier.parse(o.get(key).getAsString()); }
        private NativeOre decode(Identifier key) {
            var placement = Objects.requireNonNull(placed.get(key), "Missing placed feature");
            var feature = Objects.requireNonNull(features.get(id(placement,"feature")), "Missing ore feature");
            if (!id(feature,"type").equals(Identifier.parse("ore"))
                    || feature.has("discard_chance_on_air_exposure") && feature.get("discard_chance_on_air_exposure").getAsDouble() != 0)
                throw new IllegalArgumentException("Expected ore without exposure filtering");
            int size = feature.get("size").getAsInt(), count = 1, min = -1, max = -1;
            var seen = new HashSet<String>();
            for (var node : placement.getAsJsonArray("placement")) {
                var o = node.getAsJsonObject();
                String type = id(o,"type").toString();
                if (!seen.add(type)) throw new IllegalArgumentException("Duplicate " + type);
                switch (type) {
                    case "minecraft:count" -> count = o.get("count").getAsInt();
                    case "minecraft:in_square" -> {}
                    case "minecraft:height_range" -> {
                        var h = o.getAsJsonObject("height");
                        if (h.has("absolute")) min = max = h.get("absolute").getAsInt();
                        else {
                            if (!id(h,"type").equals(Identifier.parse("uniform"))) throw new IllegalArgumentException("Expected uniform height");
                            min = h.getAsJsonObject("min_inclusive").get("absolute").getAsInt();
                            max = h.getAsJsonObject("max_inclusive").get("absolute").getAsInt();
                        }
                    }
                    default -> throw new IllegalArgumentException("Unsupported MITE placement " + type);
                }
            }
            if (size < 1 || size > 64 || count < 1 || count > 256 || min < 0 || max < min || max > 255
                    || !seen.contains("minecraft:in_square")) throw new IllegalArgumentException("Invalid ore placement");
            return new NativeOre(key, BLOCK.getValueOrThrow(id(feature,"state")).blockID,
                    BLOCK.getValueOrThrow(id(feature,"target")).blockID, size, count, min, max);
        }
    }

    void place(World world, int x, int z) {
        var random = new Random(world.getSeed() ^ (long)x * 341873128712L ^ (long)z * 132897987541L ^ id.toString().hashCode());
        var vein = new WorldGenMinable(block, size, target);
        for (int i = 0; i < count; i++)
            vein.generate(world, random, x + random.nextInt(16), random.nextInt(min, max + 1), z + random.nextInt(16));
    }
}

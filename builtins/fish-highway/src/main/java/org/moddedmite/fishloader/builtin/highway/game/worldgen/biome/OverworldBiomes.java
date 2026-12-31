package org.moddedmite.fishloader.builtin.highway.game.worldgen.biome;

import java.util.*;
import java.util.function.IntFunction;
import net.minecraft.BiomeGenBase;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;

/** R196 base biome selection, before zoom, hills, shores and rivers. Register on both sides during mod initialization. */
public final class OverworldBiomes {
    private OverworldBiomes() {}

    private static final Map<Identifier,BiomeGenBase> custom = new TreeMap<>();
    private static final Map<BiomeGenBase,Identifier> ids = new IdentityHashMap<>();
    private static final Map<Integer,SortedMap<Identifier,Float>> pending = new TreeMap<>();
    private record Choice(int slot, double limit) {}
    private static volatile Choice[][] rules;
    private static List<String> layout = List.of();

    public static Map<Identifier,BiomeGenBase> registered() { return Collections.unmodifiableMap(custom); }
    public static Identifier idOf(BiomeGenBase biome) { return ids.get(biome); }
    public static List<String> layout() { return layout; }

    private static void checkOpen() {
        if (rules != null) throw new IllegalStateException("Overworld biome registration is closed");
    }

    /** The R196 constructor writes biomeList directly. Reserve an explicit stable byte slot before invoking it. */
    public static synchronized <B extends BiomeGenBase> B register(Identifier id, int slot, IntFunction<B> factory) {
        checkOpen();
        Objects.requireNonNull(factory);
        if (BiomeRules.legacyBiomes().containsKey(Objects.requireNonNull(id)))
            throw new IllegalArgumentException("Duplicate overworld biome " + id);
        if (slot < 0 || slot >= 255 || BiomeGenBase.biomeList[slot] != null)
            throw new IllegalArgumentException("Unavailable biome slot " + slot + " for " + id);
        try {
            B biome = factory.apply(slot);
            if (biome == null || biome.biomeID != slot || BiomeGenBase.biomeList[slot] != biome)
                throw new IllegalArgumentException("Factory did not construct " + id + " in slot " + slot);
            if (biome.biomeName == null || biome.biomeName.isBlank()) biome.biomeName = id.toString();
            ids.put(biome, id);
            custom.put(id, biome);
            return biome;
        } catch (RuntimeException | Error failure) {
            BiomeGenBase.biomeList[slot] = null;
            throw failure;
        }
    }

    /** Absolute shares of the original source, never chained. The unused share keeps the source. */
    public static synchronized void replace(BiomeGenBase source, BiomeGenBase target, float probability) {
        checkOpen();
        if (source != BiomeGenBase.ocean && source != BiomeGenBase.icePlains && source != BiomeGenBase.desert
                && source != BiomeGenBase.forest && source != BiomeGenBase.extremeHills && source != BiomeGenBase.swampland
                && source != BiomeGenBase.plains && source != BiomeGenBase.taiga && source != BiomeGenBase.jungle)
            throw new IllegalArgumentException("Not a GenLayerBiome source: " + source);
        var id = BiomeRules.idOf(Objects.requireNonNull(target));
        if (source == target || id == null || BiomeRules.legacyBiomes().get(id) != target)
            throw new IllegalArgumentException("Invalid overworld replacement " + id);
        if (!(probability > 0 && probability <= 1)) throw new IllegalArgumentException("Invalid probability " + probability);
        var entries = pending.computeIfAbsent(source.biomeID, ignored -> new TreeMap<>());
        if (entries.containsKey(id)) throw new IllegalArgumentException("Duplicate replacement " + id);
        if ((float)(entries.values().stream().mapToDouble(Float::doubleValue).sum() + probability) > 1)
            throw new IllegalArgumentException("Replacement probabilities exceed 1 for " + source.biomeName);
        entries.put(id, probability);
    }

    public static synchronized void freeze() {
        checkOpen();
        var bindings = new ArrayList<String>();
        custom.forEach((key, biome) -> {
            if (BiomeGenBase.biomeList[biome.biomeID] != biome)
                throw new IllegalStateException("Biome slot overwritten for " + key);
            bindings.add("biome/" + key + "/" + biome.biomeID);
        });
        var compiled = new Choice[pending.isEmpty() ? 0 : 256][];
        pending.forEach((source, entries) -> {
            var choices = new ArrayList<Choice>();
            double limit = 0;
            for (var entry : entries.entrySet()) {
                int slot = BiomeRules.legacyBiomes().get(entry.getKey()).biomeID;
                limit += entry.getValue();
                choices.add(new Choice(slot, limit));
                bindings.add("replace/" + source + "/" + slot + "/" + entry.getValue());
            }
            compiled[source] = choices.toArray(Choice[]::new);
        });
        layout = List.copyOf(bindings);
        rules = compiled;
        pending.clear();
    }

    public static void apply(long seed, int x, int z, int width, int height, int[] cells) {
        var table = rules;
        if (table == null || table.length == 0) return;
        var random = new LegacyRandomSource(0);
        for (int dz = 0, i = 0; dz < height; dz++) for (int dx = 0; dx < width; dx++, i++) {
            int source = cells[i];
            if (source < 0 || source >= table.length || table[source] == null) continue;
            long position = PositionalRandomFactory.positionSeed(x + dx, source, z + dz);
            random.setSeed(seed ^ position);
            float roll = random.nextFloat();
            for (var choice : table[source]) {
                if (roll < choice.limit()) {
                    cells[i] = choice.slot();
                    break;
                }
            }
        }
    }
}

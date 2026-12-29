package net.minecraft.world.level.levelgen;

import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Cache ownership is one seed and one immutable parameter set. */
public final class RandomState {
    private final long seed;
    private final WorldgenRandom.Algorithm algorithm;
    private final PositionalRandomFactory root;
    private final Map<Identifier, NormalNoise> definitions;
    private final Map<Identifier, Noise> noises = new ConcurrentHashMap<>();

    public RandomState(long seed, WorldgenRandom.Algorithm algorithm, Map<Identifier, NormalNoise> definitions) {
        this.seed = seed;
        this.algorithm = algorithm;
        root = algorithm.newInstance(seed).forkPositional();
        this.definitions = Map.copyOf(definitions);
    }

    public long seed() { return seed; }

    public boolean hasNoise(Identifier id) { return definitions.containsKey(id); }

    public Noise getOrCreateNoise(ResourceKey<NormalNoise> key) { return noise(key.identifier()); }

    public PositionalRandomFactory getOrCreateRandomFactory(Identifier id) {
        return root.fromHashOf(id.toString()).forkPositional();
    }

    public Noise noise(Identifier id) {
        return noises.computeIfAbsent(id, key -> {
            NormalNoise definition = definitions.get(key);
            if (definition == null) throw new IllegalArgumentException("Missing noise " + key);
            return switch (key.toString()) {
                case "minecraft:nether/temperature" -> definition.legacyNether(legacy(seed));
                case "minecraft:nether/vegetation" -> definition.legacyNether(legacy(seed + 1));
                default -> definition.create(root.fromHashOf(key.toString()));
            };
        });
    }

    private static LegacyRandomSource legacy(long seed) {
        return new LegacyRandomSource(seed);
    }

    public DensitySampler blended(BlendedNoise definition) {
        return definition.compileSampler(algorithm == WorldgenRandom.Algorithm.LEGACY
                ? legacy(seed) : root.fromHashOf("minecraft:terrain"));
    }

    public DensitySampler outerIslands() {
        var random = legacy(seed);
        random.consumeCount(17292);
        var noise = new SimplexNoise(random, true);
        return (x, y, z) -> islandHeight(noise, x / 8, z / 8);
    }

    private static float islandHeight(SimplexNoise noise, int x, int z) {
        float height = -100;
        for (int i = -12; i <= 12; i++) {
            for (int j = -12; j <= 12; j++) {
                long cx = x / 2 + i, cz = z / 2 + j;
                if (cx*cx + cz*cz <= 4096 || noise.get(cx, cz) >= -0.9f) continue;
                float size = (Math.abs((float) cx) * 3439 + Math.abs((float) cz) * 147) % 13 + 9;
                int dx = x % 2 - 2*i, dz = z % 2 - 2*j;
                height = Math.max(height, 100 - (float) Math.sqrt(dx*dx + dz*dz) * size);
            }
        }
        return (Math.min(height, 80) - 8) / 128;
    }
}

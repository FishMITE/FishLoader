package org.moddedmite.fishloader.builtin.highway.api.worldgen;

import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** Shared across the game, generation and dimension modules without loading game classes in the parent. */
public final class BiomeEdits {
    private BiomeEdits() {}
    public static final List<String> STEPS = List.of("raw_generation", "lakes", "local_modifications",
            "underground_structures", "surface_structures", "strongholds", "underground_ores",
            "underground_decoration", "fluid_springs", "vegetal_decoration", "top_layer_modification");
    public record Edit(int step, Identifier id, boolean add, String origin) {}
    public record Plan(List<Edit> features, List<Edit> carvers) {
        public Plan { features = List.copyOf(features); carvers = List.copyOf(carvers); }
    }
    private static volatile Function<Identifier, Plan> plans = id -> new Plan(List.of(), List.of());
    public static void bind(Function<Identifier, Plan> source) { plans = Objects.requireNonNull(source); }
    public static Plan plan(Identifier biome) { return plans.apply(biome); }
}

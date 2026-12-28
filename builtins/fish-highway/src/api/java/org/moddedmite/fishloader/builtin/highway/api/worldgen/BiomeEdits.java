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
    public interface Spawns {
        List<?> apply(Identifier biome, Class<?> category, List<?> original);
    }
    private record Host(Function<Identifier, Plan> plans, Spawns spawns) {}
    private static volatile Host host = new Host(id -> new Plan(List.of(), List.of()), (id, category, base) -> base);
    public static void bind(Function<Identifier, Plan> plans, Spawns spawns) { host = new Host(plans, spawns); }
    public static Plan plan(Identifier biome) { return host.plans.apply(biome); }
    public static List<?> spawns(Identifier biome, Class<?> category, List<?> original) {
        return host.spawns.apply(biome, category, original);
    }
}

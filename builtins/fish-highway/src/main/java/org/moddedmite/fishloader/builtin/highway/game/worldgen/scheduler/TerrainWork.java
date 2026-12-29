package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.*;
import com.google.gson.JsonElement;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

/** Only for audited, immutable inputs. No shared base cache, writer, generator or world. */
public record TerrainWork<S>(Identifier dimension, WorldgenPacks.PipelineInput<S> input,
                             List<S> states, ChunkTerrainBuilder.Palette<S> palette, int lavaLevel)
        implements TerrainScheduler.Work {
    public TerrainWork {
        states = List.copyOf(states);
        if (!states.getFirst().equals(palette.air())) throw new IllegalArgumentException("Palette must start with air");
    }

    // Only inline built-ins with no user-supplied sampler or mutable evaluation state.
    private static boolean supported(JsonElement node, int depth) {
        if (depth>16 || node==null) return false;
        if (node.isJsonPrimitive()) return node.getAsJsonPrimitive().isNumber();
        if (!node.isJsonObject()) return false;
        var o = node.getAsJsonObject();
        if (!o.has("type")) return false;
        return switch (Identifier.parse(o.get("type").getAsString()).toString()) {
            case "minecraft:gradient", "minecraft:constant" -> true;
            case "minecraft:noise" -> !o.has("shift_x") && !o.has("shift_y") && !o.has("shift_z");
            case "minecraft:add", "minecraft:sub", "minecraft:mul", "minecraft:min", "minecraft:max" ->
                    supported(o.get("left"),depth+1) && supported(o.get("right"),depth+1);
            default -> false;
        };
    }

    /** Built on the owner. Only integer palette indices cross the thread boundary. */
    public static <S> Optional<TerrainWork<Integer>> detached(Identifier dimension,
            WorldgenPacks.PipelineInput<S> input, List<S> states, ChunkTerrainBuilder.Palette<S> palette, int lava) {
        var config = input.config();
        var settings = config.settings();
        if (input.physical().height()>384 || !input.structures().isEmpty() || !input.features().steps().isEmpty()
                || settings.materialRule().isPresent() || settings.aquifers().isPresent()
                || settings.defaultFluid().isPresent() || states.size()>4096) return Optional.empty();
        var biomes = input.biomeSource().possibleBiomes();
        if (biomes.size()!=1) return Optional.empty();
        var biome = biomes.iterator().next();
        var carvers = input.carvers().get(biome);
        if (carvers==null || !carvers.isEmpty()) return Optional.empty();
        for (var node : settings.router().toJson().getAsJsonObject().entrySet())
            if (!supported(node.getValue(),0)) return Optional.empty();
        int rock = states.indexOf(palette.rock()), water = states.indexOf(palette.water());
        int hot = states.indexOf(palette.lava());
        if (rock<1 || water<0 || hot<0) return Optional.empty();
        var indices = java.util.stream.IntStream.range(0,states.size()).boxed().toList();
        var indexed = new ChunkTerrainBuilder.Palette<Integer>(0,water,hot,rock,index -> index==rock,index -> false);
        var terrain = new WorldgenPacks.Terrain<Integer>(settings,config.router(),config.heights(),
                Optional.empty(),context -> null,Aquifer::createDisabled);
        var detached = new WorldgenPacks.PipelineInput<>(input.seed(),input.physical(),terrain,
                input.biomeSource(),Map.of(biome,List.of()),List.of(),new FeatureSorter<Integer,Identifier>(List.of()));
        return Optional.of(new TerrainWork<>(dimension,detached,indices,indexed,lava));
    }

    @Override public PreparedTerrain compute(Chunk target, Runnable checkpoint) {
        checkpoint.run();
        var region = new MemoryRegion<>(input.physical(),target.x(),target.z(),2,2,states);
        return input.create(region,palette,lavaLevel).prepareTerrain(target,dimension.toString(),null,checkpoint);
    }
}

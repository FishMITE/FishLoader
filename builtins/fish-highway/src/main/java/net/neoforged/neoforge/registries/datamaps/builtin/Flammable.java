package net.neoforged.neoforge.registries.datamaps.builtin;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import java.util.function.BiConsumer;
import net.minecraft.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.block.FireTables;

public record Flammable(int igniteOdds, int burnOdds) {
    static void buildClientDefaults(BiConsumer<ResourceKey<Block>, Flammable> add) {
        var tables = (FireTables)(Object)Block.fire;
        var registry = BuiltInRegistries.BLOCK;
        for (var block : registry) {
            var value = tables.highway$defaults(block.blockID);
            if (value != null) add.accept(registry.getResourceKeyOrThrow(block), value);
        }
    }

    private static final Codec<Integer> ODDS = Codec.intRange(0, Integer.MAX_VALUE);
    public static final Codec<Flammable> CODEC = Codec.mapPair(ODDS.fieldOf("ignite_odds"), ODDS.fieldOf("burn_odds"))
            .codec().xmap(p -> new Flammable(p.getFirst(), p.getSecond()), f -> Pair.of(f.igniteOdds, f.burnOdds));
}

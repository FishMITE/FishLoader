package net.neoforged.neoforge.registries.datamaps.builtin;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;

public record Flammable(int igniteOdds, int burnOdds) {
    private static final Codec<Integer> ODDS = Codec.intRange(0, Integer.MAX_VALUE);
    public static final Codec<Flammable> CODEC = Codec.mapPair(ODDS.fieldOf("ignite_odds"), ODDS.fieldOf("burn_odds"))
            .codec().xmap(p -> new Flammable(p.getFirst(), p.getSecond()), f -> Pair.of(f.igniteOdds, f.burnOdds));
}

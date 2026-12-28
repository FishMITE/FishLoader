package net.minecraft.world.level.levelgen.feature.stateproviders;

import java.util.List;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;

public record RuleBasedStateProvider<S>(BlockStateProvider<S> fallback, List<Rule<S>> rules)
        implements BlockStateProvider<S> {
    public record Rule<S>(BlockPredicate<S> ifTrue, BlockStateProvider<S> then) {}

    public RuleBasedStateProvider { rules = List.copyOf(rules); }

    @Override public S getState(RandomSource random, Pos pos) {
        throw new IllegalStateException("Rule-based providers require a region");
    }

    @Override public S getOptionalState(RegionView<S> region, RandomSource random, Pos pos) {
        for (var rule : rules) {
            if (!rule.ifTrue.test(region,pos)) continue;
            S result = rule.then.getOptionalState(region,random,pos);
            if (result != null) return result;
        }
        return fallback == null ? null : fallback.getOptionalState(region,random,pos);
    }
}

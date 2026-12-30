package net.minecraft.world.level.levelgen.feature.stateproviders;

import java.util.List;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;

public record RuleBasedSampler<S>(TerrainStateSampler<S> fallback, List<Rule<S>> rules)
        implements TerrainStateSampler<S> {
    public record Rule<S>(TerrainPredicate<S> ifTrue, TerrainStateSampler<S> then) {}

    public RuleBasedSampler { rules = List.copyOf(rules); }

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

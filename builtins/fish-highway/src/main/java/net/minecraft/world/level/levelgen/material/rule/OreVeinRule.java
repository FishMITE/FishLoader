package net.minecraft.world.level.levelgen.material.rule;

import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.material.MaterialRules;

public record OreVeinRule<S>(S ore, S raw, S filler, float rawOreChance, DensitySampler density,
                             DensitySampler richness, DensitySampler fillerGap, PositionalRandomFactory random)
        implements MaterialRules.Rule<S> {
    @Override public S apply(MaterialRules.Context c) {
        float chance = c.sample(density);
        if (chance <= 0) return null;
        var r = random.at(c.x(),c.y(),c.z());
        if (r.nextFloat() > chance) return null;
        if (r.nextFloat() < c.sample(richness) && c.sample(fillerGap) < 0)
            return r.nextFloat() < rawOreChance ? raw : ore;
        return filler;
    }
}

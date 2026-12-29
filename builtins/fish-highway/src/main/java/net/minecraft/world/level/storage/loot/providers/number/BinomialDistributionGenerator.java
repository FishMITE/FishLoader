package net.minecraft.world.level.storage.loot.providers.number;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record BinomialDistributionGenerator(NumberProvider n, NumberProvider p) implements NumberProvider {
    public static final MapCodec<BinomialDistributionGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            NumberProviders.CODEC.fieldOf("n").forGetter(BinomialDistributionGenerator::n),
            NumberProviders.CODEC.fieldOf("p").forGetter(BinomialDistributionGenerator::p)
    ).apply(i, BinomialDistributionGenerator::new));

    public static BinomialDistributionGenerator binomial(int n, float p) {
        return new BinomialDistributionGenerator(ConstantValue.exactly(n), ConstantValue.exactly(p));
    }

    @Override
    public int getInt(LootContext context) {
        int trials = n.getInt(context);
        float prob = p.getFloat(context);
        int hits = 0;
        var rand = context.getRandom();
        for (int i = 0; i < trials; i++) if (rand.nextFloat() < prob) hits++;
        return hits;
    }

    @Override public float getFloat(LootContext context) { return getInt(context); }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<>(n.getReferencedContextParams());
        set.addAll(p.getReferencedContextParams());
        return set;
    }

    @Override public LootNumberProviderType getType() { return LootRegistries.BINOMIAL; }
}

package net.minecraft.world.level.storage.loot.providers.number;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record UniformGenerator(NumberProvider min, NumberProvider max) implements NumberProvider {
    public static final MapCodec<UniformGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            NumberProviders.CODEC.fieldOf("min").forGetter(UniformGenerator::min),
            NumberProviders.CODEC.fieldOf("max").forGetter(UniformGenerator::max)
    ).apply(i, UniformGenerator::new));

    public static UniformGenerator between(float min, float max) {
        return new UniformGenerator(ConstantValue.exactly(min), ConstantValue.exactly(max));
    }

    @Override
    public int getInt(LootContext context) {
        int lo = min.getInt(context);
        int hi = max.getInt(context);
        if (lo >= hi) return lo;
        return lo + context.getRandom().nextInt(hi - lo + 1);
    }

    @Override
    public float getFloat(LootContext context) {
        float lo = min.getFloat(context);
        float hi = max.getFloat(context);
        if (lo >= hi) return lo;
        return lo + context.getRandom().nextFloat() * (hi - lo);
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<>(min.getReferencedContextParams());
        set.addAll(max.getReferencedContextParams());
        return set;
    }

    @Override public LootNumberProviderType getType() { return LootRegistries.UNIFORM; }
}

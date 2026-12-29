package net.minecraft.world.level.storage.loot;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import net.minecraft.world.level.storage.loot.providers.number.NumberProviders;

public record IntRange(Optional<NumberProvider> min, Optional<NumberProvider> max) {
    private static final Codec<IntRange> RECORD_CODEC = RecordCodecBuilder.create(i -> i.group(
            NumberProviders.CODEC.optionalFieldOf("min").forGetter(IntRange::min),
            NumberProviders.CODEC.optionalFieldOf("max").forGetter(IntRange::max)
    ).apply(i, IntRange::new));

    public static final Codec<IntRange> CODEC = Codec.either(Codec.INT, RECORD_CODEC).xmap(
            e -> e.map(IntRange::exact, r -> r),
            r -> r.min.isPresent() && r.max.isPresent()
                    && r.min.get() instanceof ConstantValue a && r.max.get() instanceof ConstantValue b
                    && a.value() == b.value() ? Either.left(Math.round(a.value())) : Either.right(r)
    );

    public static IntRange exact(int value) {
        var c = ConstantValue.exactly(value);
        return new IntRange(Optional.of(c), Optional.of(c));
    }
    public static IntRange range(int min, int max) {
        return new IntRange(Optional.of(ConstantValue.exactly(min)), Optional.of(ConstantValue.exactly(max)));
    }
    public static IntRange lowerBound(int min) { return new IntRange(Optional.of(ConstantValue.exactly(min)), Optional.empty()); }
    public static IntRange upperBound(int max) { return new IntRange(Optional.empty(), Optional.of(ConstantValue.exactly(max))); }

    public Set<LootContextParam<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<LootContextParam<?>>();
        min.ifPresent(p -> set.addAll(p.getReferencedContextParams()));
        max.ifPresent(p -> set.addAll(p.getReferencedContextParams()));
        return set;
    }

    public int clamp(LootContext context, int value) {
        if (min.isPresent()) value = Math.max(value, min.get().getInt(context));
        if (max.isPresent()) value = Math.min(value, max.get().getInt(context));
        return value;
    }

    public boolean test(LootContext context, int value) {
        return (min.isEmpty() || value >= min.get().getInt(context))
                && (max.isEmpty() || value <= max.get().getInt(context));
    }
}

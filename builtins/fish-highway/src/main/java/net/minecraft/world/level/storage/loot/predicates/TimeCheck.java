package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record TimeCheck(Optional<Long> period, IntRange value) implements LootItemCondition {
    public static final MapCodec<TimeCheck> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.LONG.optionalFieldOf("period").forGetter(TimeCheck::period),
            IntRange.CODEC.fieldOf("value").forGetter(TimeCheck::value)
    ).apply(i, TimeCheck::new));

    @Override
    public boolean test(LootContext context) {
        var level = context.getLevel();
        if (level == null) return false;
        long time = level.getTotalWorldTime();
        if (period.isPresent() && period.get() > 0) time %= period.get();
        return value.test(context, (int) time);
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return value.getReferencedContextParams(); }
    @Override public LootItemConditionType getType() { return LootRegistries.TIME_CHECK; }
}

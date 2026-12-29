package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.providers.number.*;

public record ValueCheckCondition(NumberProvider provider, IntRange range) implements LootItemCondition {
    public static final MapCodec<ValueCheckCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            NumberProviders.CODEC.fieldOf("value").forGetter(ValueCheckCondition::provider),
            IntRange.CODEC.fieldOf("range").forGetter(ValueCheckCondition::range)
    ).apply(i, ValueCheckCondition::new));

    @Override
    public boolean test(LootContext context) {
        return range.test(context, provider.getInt(context));
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<>(provider.getReferencedContextParams());
        set.addAll(range.getReferencedContextParams());
        return set;
    }

    @Override public LootItemConditionType getType() { return LootRegistries.VALUE_CHECK; }
}

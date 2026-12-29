package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class LimitCount extends LootItemConditionalFunction {
    public static final MapCodec<LimitCount> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(
            IntRange.CODEC.fieldOf("limit").forGetter(f -> f.limiter)
    ).apply(i, LimitCount::new));

    private final IntRange limiter;

    private LimitCount(List<LootItemCondition> conditions, IntRange limiter) {
        super(conditions);
        this.limiter = limiter;
    }

    public static LootItemConditionalFunction.Builder<?> limitCount(IntRange limit) {
        return simpleBuilder(conditions -> new LimitCount(conditions, limit));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null) return null;
        stack.stackSize = Math.max(0, limiter.clamp(context, stack.stackSize));
        return stack;
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return limiter.getReferencedContextParams(); }
    @Override public LootItemFunctionType<LimitCount> getType() { return LootRegistries.LIMIT_COUNT; }
}

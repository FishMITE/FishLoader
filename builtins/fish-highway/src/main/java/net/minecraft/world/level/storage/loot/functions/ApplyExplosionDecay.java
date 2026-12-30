package net.minecraft.world.level.storage.loot.functions;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class ApplyExplosionDecay extends LootItemConditionalFunction {
    public static final MapCodec<ApplyExplosionDecay> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i)
            .apply(i, ApplyExplosionDecay::new));

    private ApplyExplosionDecay(List<LootItemCondition> conditions) { super(conditions); }

    public static LootItemConditionalFunction.Builder<?> explosionDecay() {
        return simpleBuilder(ApplyExplosionDecay::new);
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null) return null;
        Float radius = context.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS);
        if (radius != null && radius > 0.0F) {
            float chance = 1.0F / radius;
            int remaining = 0;
            var rand = context.getRandom();
            for (int i = 0; i < stack.stackSize; i++) {
                if (rand.nextFloat() <= chance) remaining++;
            }
            stack.stackSize = remaining;
        }
        return stack;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.EXPLOSION_RADIUS); }
    @Override public LootItemFunctionType<ApplyExplosionDecay> getType() { return LootRegistries.EXPLOSION_DECAY; }
}

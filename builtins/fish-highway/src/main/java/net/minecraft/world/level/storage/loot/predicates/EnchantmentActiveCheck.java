package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public record EnchantmentActiveCheck(boolean active) implements LootItemCondition {
    public static final MapCodec<EnchantmentActiveCheck> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.BOOL.fieldOf("active").forGetter(EnchantmentActiveCheck::active)
    ).apply(i, EnchantmentActiveCheck::new));

    @Override
    public boolean test(LootContext context) {
        Boolean flag = context.getOptionalParameter(LootContextParams.ENCHANTMENT_ACTIVE);
        return flag != null && flag == active;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.ENCHANTMENT_ACTIVE); }
    @Override public LootItemConditionType getType() { return LootRegistries.ENCHANTMENT_ACTIVE_CHECK; }
}

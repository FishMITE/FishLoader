package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public record TargetedConditionalEffect<T>(EnchantmentTarget enchanted, EnchantmentTarget affected,
                                            T effect, Optional<Holder<LootItemCondition>> requirements) {
    public static <T> Codec<TargetedConditionalEffect<T>> codec(Codec<T> effect) {
        return RecordCodecBuilder.create(i -> i.group(
                EnchantmentTarget.CODEC.fieldOf("enchanted").forGetter(TargetedConditionalEffect::enchanted),
                EnchantmentTarget.CODEC.fieldOf("affected").forGetter(TargetedConditionalEffect::affected),
                effect.fieldOf("effect").forGetter(TargetedConditionalEffect::effect),
                LootItemCondition.CODEC.optionalFieldOf("requirements").forGetter(TargetedConditionalEffect::requirements)
        ).apply(i, TargetedConditionalEffect::new));
    }

    public static <T> Codec<TargetedConditionalEffect<T>> equipmentDropsCodec(Codec<T> effectCodec) {
        return RecordCodecBuilder.create(i -> i.group(
                EnchantmentTarget.CODEC.validate(side -> side == EnchantmentTarget.DAMAGING_ENTITY
                        ? com.mojang.serialization.DataResult.error(() -> "Expected attacker or victim")
                        : com.mojang.serialization.DataResult.success(side)).fieldOf("enchanted")
                        .forGetter(TargetedConditionalEffect<T>::enchanted),
                effectCodec.fieldOf("effect").forGetter(TargetedConditionalEffect<T>::effect),
                LootItemCondition.CODEC.optionalFieldOf("requirements").forGetter(TargetedConditionalEffect<T>::requirements)
        ).apply(i, (side, effect, requirements) -> new TargetedConditionalEffect<>(
                side, EnchantmentTarget.VICTIM, effect, requirements)));
    }

    public boolean matches(EnchantmentContext context) {
        return requirements.isEmpty() || requirements.get().value().test(context.lootContext());
    }
}

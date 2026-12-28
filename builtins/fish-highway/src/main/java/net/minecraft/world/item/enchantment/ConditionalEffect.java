package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;
import java.util.Optional;

public record ConditionalEffect<T>(T effect, Optional<EnchantmentCondition> requirements) {
    public ConditionalEffect {
        Objects.requireNonNull(effect);
        Objects.requireNonNull(requirements);
    }

    public boolean matches(EnchantmentContext context) {
        return requirements.isEmpty() || requirements.get().test(context);
    }

    public static <T> Codec<ConditionalEffect<T>> codec(Codec<T> effect) {
        return RecordCodecBuilder.create(i -> i.group(
                effect.fieldOf("effect").forGetter(ConditionalEffect::effect),
                EnchantmentCondition.CODEC.optionalFieldOf("requirements").forGetter(ConditionalEffect::requirements)
        ).apply(i, ConditionalEffect::new));
    }
}

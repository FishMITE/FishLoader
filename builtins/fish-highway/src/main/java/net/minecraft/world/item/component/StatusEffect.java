package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.PotionEffect;
import static net.minecraft.core.registries.BuiltInRegistries.POTION;

public record StatusEffect(Identifier id, int duration, int amplifier, boolean ambient) {
    public static final Codec<StatusEffect> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("id").forGetter(StatusEffect::id),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("duration").forGetter(StatusEffect::duration),
            Codec.intRange(0, 255).optionalFieldOf("amplifier", 0).forGetter(StatusEffect::amplifier),
            Codec.BOOL.optionalFieldOf("ambient", false).forGetter(StatusEffect::ambient)
    ).apply(i, StatusEffect::new));

    public StatusEffect {
        Objects.requireNonNull(id);
        if (duration < 0 || amplifier < 0 || amplifier > 255) throw new IllegalArgumentException("Invalid potion effect");
    }
    public PotionEffect create() {
        return new PotionEffect(POTION.getValueOrThrow(id).id, duration, amplifier, ambient);
    }
    public static StatusEffect of(PotionEffect effect) {
        return new StatusEffect(POTION.getResourceKeyOrThrow(effect.getPotion()).identifier(), effect.getDuration(),
                effect.getAmplifier(), effect.getIsAmbient());
    }
}

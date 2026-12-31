package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.predicates.PredicateCodecs;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.PotionEffect;
import static net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT;

public record StatusEffect(Identifier id, int duration, int amplifier, boolean ambient, boolean showParticles, boolean showIcon) {
    public static final Codec<StatusEffect> CODEC = PredicateCodecs.record(i -> i.group(
            Identifier.CODEC.fieldOf("id").forGetter(StatusEffect::id),
            Codec.intRange(-1, Integer.MAX_VALUE).optionalFieldOf("duration", 0).forGetter(StatusEffect::duration),
            Codec.intRange(0, 255).optionalFieldOf("amplifier", 0).forGetter(StatusEffect::amplifier),
            Codec.BOOL.optionalFieldOf("ambient", false).forGetter(StatusEffect::ambient),
            Codec.BOOL.optionalFieldOf("show_particles", true).forGetter(StatusEffect::showParticles),
            Codec.BOOL.optionalFieldOf("show_icon").forGetter(e -> Optional.of(e.showIcon()))
    ).apply(i, (id, duration, amplifier, ambient, particles, icon) ->
            new StatusEffect(id, duration, amplifier, ambient, particles, icon.orElse(particles))));

    public StatusEffect {
        Objects.requireNonNull(id);
        if (duration < -1 || amplifier < 0 || amplifier > 255) throw new IllegalArgumentException("Invalid potion effect");
    }
    public PotionEffect create() {
        return new PotionEffect(MOB_EFFECT.getValueOrThrow(id).id, duration == -1 ? Integer.MAX_VALUE : duration, amplifier, ambient);
    }
    public static StatusEffect of(PotionEffect effect) {
        return new StatusEffect(MOB_EFFECT.getResourceKeyOrThrow(effect.getPotion()).identifier(), effect.getDuration(),
                effect.getAmplifier(), effect.getIsAmbient(), true, true);
    }
}

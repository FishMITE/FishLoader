package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.predicates.PredicateCodecs;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemUseAnimation;

public record Consumable(float consumeSeconds, ItemUseAnimation animation, Optional<Holder<SoundEvent>> sound, boolean hasConsumeParticles, List<ConsumeEffect> onConsumeEffects) {
    public static final Codec<Consumable> CODEC = PredicateCodecs.record(i -> i.group(
            Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("consume_seconds", 1.6f).forGetter(Consumable::consumeSeconds),
            ItemUseAnimation.CODEC.optionalFieldOf("animation", ItemUseAnimation.EAT).forGetter(Consumable::animation),
            SoundEvent.CODEC.optionalFieldOf("sound").forGetter(Consumable::sound),
            Codec.BOOL.optionalFieldOf("has_consume_particles", true).forGetter(Consumable::hasConsumeParticles),
            ConsumeEffect.CODEC.listOf(0, 64).optionalFieldOf("on_consume_effects", List.of()).forGetter(Consumable::onConsumeEffects)
    ).apply(i, Consumable::new));

    public Consumable {
        onConsumeEffects = List.copyOf(onConsumeEffects);
        if (consumeSeconds < 0 || !Float.isFinite(consumeSeconds) || onConsumeEffects.size() > 64)
            throw new IllegalArgumentException("Invalid consumable");
    }
    public Consumable(float seconds, ItemUseAnimation animation) { this(seconds, animation, Optional.empty(), true, List.of()); }
    public int consumeTicks() { return (int)(consumeSeconds * 20); }
}

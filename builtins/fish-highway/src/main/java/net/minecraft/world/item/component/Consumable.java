package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record Consumable(int ticks, boolean drink, String sound, boolean hasConsumeParticles, List<ConsumeEffect> onConsumeEffects) {
    public static final Codec<Consumable> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 32767).fieldOf("ticks").forGetter(Consumable::ticks),
            Codec.BOOL.optionalFieldOf("drink", false).forGetter(Consumable::drink),
            Codec.string(0, 256).optionalFieldOf("sound", "").forGetter(Consumable::sound),
            Codec.BOOL.optionalFieldOf("has_consume_particles", true).forGetter(Consumable::hasConsumeParticles),
            ConsumeEffect.CODEC.listOf(0, 64).optionalFieldOf("on_consume_effects", List.of()).forGetter(Consumable::onConsumeEffects)
    ).apply(i, Consumable::new));

    public Consumable {
        onConsumeEffects = List.copyOf(onConsumeEffects);
        if (ticks < 0 || ticks > 32767 || sound.length() > 256 || onConsumeEffects.size() > 64)
            throw new IllegalArgumentException("Invalid consumable");
    }
    public Consumable(int ticks, boolean drink) { this(ticks, drink, "", true, List.of()); }
}

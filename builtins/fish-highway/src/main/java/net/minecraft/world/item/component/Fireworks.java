package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record Fireworks(int flightDuration, List<FireworkExplosion> explosions) {
    public static final Codec<Fireworks> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 127).optionalFieldOf("flight_duration", 0).forGetter(Fireworks::flightDuration),
            FireworkExplosion.CODEC.listOf(0, 256).optionalFieldOf("explosions", List.of()).forGetter(Fireworks::explosions)
    ).apply(i, Fireworks::new));

    public Fireworks {
        explosions = List.copyOf(explosions);
        if (flightDuration < 0 || flightDuration > 127 || explosions.size() > 256)
            throw new IllegalArgumentException("Invalid rocket");
    }
}

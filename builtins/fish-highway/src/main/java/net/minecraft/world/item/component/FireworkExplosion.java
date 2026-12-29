package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record FireworkExplosion(Shape shape, List<Integer> colors, List<Integer> fadeColors, boolean hasTrail, boolean hasTwinkle) {
    public static final Codec<FireworkExplosion> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.xmap(s -> Shape.valueOf(s.toUpperCase(Locale.ROOT)), s -> s.name().toLowerCase(Locale.ROOT)).fieldOf("shape").forGetter(FireworkExplosion::shape),
            Codec.INT.listOf(0, 256).optionalFieldOf("colors", List.of()).forGetter(FireworkExplosion::colors),
            Codec.INT.listOf(0, 256).optionalFieldOf("fade_colors", List.of()).forGetter(FireworkExplosion::fadeColors),
            Codec.BOOL.optionalFieldOf("has_trail", false).forGetter(FireworkExplosion::hasTrail),
            Codec.BOOL.optionalFieldOf("has_twinkle", false).forGetter(FireworkExplosion::hasTwinkle)
    ).apply(i, FireworkExplosion::new));

    public enum Shape { SMALL_BALL, LARGE_BALL, STAR, CREEPER, BURST }
    public FireworkExplosion {
        Objects.requireNonNull(shape);
        colors = List.copyOf(colors);
        fadeColors = List.copyOf(fadeColors);
        if (colors.size() > 256 || fadeColors.size() > 256) throw new IllegalArgumentException("Too many firework colors");
    }
}

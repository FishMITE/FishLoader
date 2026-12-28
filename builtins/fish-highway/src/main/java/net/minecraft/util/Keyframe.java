package net.minecraft.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record Keyframe<T>(int ticks, T value) {
    public Keyframe { if (ticks < 0) throw new IllegalArgumentException("Negative keyframe"); }

    public static <T> Codec<Keyframe<T>> codec(Codec<T> valueCodec) {
        return RecordCodecBuilder.create(
            i -> i.group(Codec.intRange(0, Integer.MAX_VALUE).fieldOf("ticks").forGetter(Keyframe::ticks), valueCodec.fieldOf("value").forGetter(Keyframe::value))
                .apply(i, Keyframe::new)
        );
    }
}

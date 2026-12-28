package net.minecraft.world.timeline;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.util.KeyframeTrack;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.modifier.AttributeModifier;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;

public record AttributeTrack<T, A>(AttributeModifier<T, A> modifier, KeyframeTrack<A> argumentTrack) {
    @SuppressWarnings("unchecked")
    public static <T> Codec<AttributeTrack<T, ?>> createCodec(EnvironmentAttribute<T> attribute) {
        var mode = Codec.STRING.validate(name -> name.equals("override") ? DataResult.success(name)
                : DataResult.error(() -> "Unsupported attribute modifier " + name));
        return RecordCodecBuilder.create(i -> i.group(
                mode.optionalFieldOf("modifier", "override").forGetter(t -> "override"),
                KeyframeTrack.mapCodec(attribute.valueCodec()).forGetter(t -> (KeyframeTrack<T>) t.argumentTrack())
        ).apply(i, (name, track) -> new AttributeTrack<>(AttributeModifier.override(), track)));
    }

    public AttributeTrackSampler<T, A> bakeSampler(EnvironmentAttribute<T> attribute, Holder<WorldClock> clock,
            Optional<Integer> period, ClockManager manager) {
        return new AttributeTrackSampler<>(clock, period, modifier, argumentTrack,
                modifier.argumentKeyframeLerp(attribute), manager);
    }

    public static DataResult<AttributeTrack<?, ?>> validatePeriod(AttributeTrack<?, ?> track, int period) {
        return KeyframeTrack.validatePeriod(track.argumentTrack(), period).map(ignored -> track);
    }
}

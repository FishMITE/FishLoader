package net.minecraft.world.timeline;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.stream.Stream;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.util.KeyframeTrack;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.modifier.AttributeModifier;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;

public record AttributeTrack<Value, Argument>(AttributeModifier<Value, Argument> modifier, KeyframeTrack<Argument> argumentTrack) {
    public static <Value> Codec<AttributeTrack<Value, ?>> createCodec(EnvironmentAttribute<Value> attribute) {
        MapCodec<AttributeModifier<Value, ?>> modifierCodec = attribute.type().modifierCodec().optionalFieldOf("modifier", AttributeModifier.override());
        // DFU 8 lacks MapCodec.dispatch. Decode the optional discriminator from the same map as the track.
        return new MapCodec<AttributeTrack<Value, ?>>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.concat(modifierCodec.keys(ops), KeyframeTrack.mapCodec(attribute.valueCodec()).keys(ops));
            }

            @Override
            public <T> DataResult<AttributeTrack<Value, ?>> decode(DynamicOps<T> ops, MapLike<T> input) {
                return modifierCodec.decode(ops, input).flatMap(modifier ->
                        createCodecWithModifier(attribute, modifier).decode(ops, input).map(track -> track));
            }

            @Override
            public <T> RecordBuilder<T> encode(AttributeTrack<Value, ?> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return encodeTrack(input, ops, modifierCodec.encode(input.modifier(), ops, prefix));
            }

            private <T, A> RecordBuilder<T> encodeTrack(AttributeTrack<Value, A> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return createCodecWithModifier(attribute, input.modifier()).encode(input, ops, prefix);
            }
        }.codec();
    }

    private static <Value, Argument> MapCodec<AttributeTrack<Value, Argument>> createCodecWithModifier(
        EnvironmentAttribute<Value> attribute, AttributeModifier<Value, Argument> modifier
    ) {
        return KeyframeTrack.mapCodec(modifier.argumentCodec(attribute))
            .xmap(track -> new AttributeTrack<>(modifier, (KeyframeTrack<Argument>)track), AttributeTrack::argumentTrack);
    }

    public AttributeTrackSampler<Value, Argument> bakeSampler(
        EnvironmentAttribute<Value> attribute, Holder<WorldClock> clock, Optional<Integer> periodTicks, ClockManager clockManager
    ) {
        return new AttributeTrackSampler<>(clock, periodTicks, this.modifier, this.argumentTrack, this.modifier.argumentKeyframeLerp(attribute), clockManager);
    }

    public static DataResult<AttributeTrack<?, ?>> validatePeriod(AttributeTrack<?, ?> track, int periodTicks) {
        return KeyframeTrack.validatePeriod(track.argumentTrack(), periodTicks).map(ignored -> track);
    }
}

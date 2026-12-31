package net.minecraft.sounds;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.Identifier;

public final class SoundEvent {
    private static final Codec<SoundEvent> RECORD_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.fieldOf("sound_id").forGetter(SoundEvent::location),
            Codec.FLOAT.optionalFieldOf("range").forGetter(SoundEvent::fixedRange)
    ).apply(instance, SoundEvent::new));

    public static final Codec<SoundEvent> DIRECT_CODEC = Codec.either(Identifier.CODEC, RECORD_CODEC).xmap(
            either -> either.map(SoundEvent::createVariableRangeEvent, event -> event),
            event -> event.fixedRange.isPresent() ? Either.right(event) : Either.left(event.location)
    );

    public static final Codec<Holder<SoundEvent>> CODEC = DIRECT_CODEC.xmap(Holder::direct, Holder::value);

    private final Identifier location;
    private final Optional<Float> fixedRange;

    private SoundEvent(Identifier location, Optional<Float> fixedRange) {
        this.location = Objects.requireNonNull(location, "location");
        this.fixedRange = Objects.requireNonNull(fixedRange, "fixedRange");
        fixedRange.ifPresent(range -> {
            if (!Float.isFinite(range) || range <= 0.0F) {
                throw new IllegalArgumentException("Sound range must be finite and positive: " + range);
            }
        });
    }

    public static SoundEvent createVariableRangeEvent(Identifier location) {
        return new SoundEvent(location, Optional.empty());
    }

    public static SoundEvent createFixedRangeEvent(Identifier location, float range) {
        return new SoundEvent(location, Optional.of(range));
    }

    public Identifier location() {
        return location;
    }

    public Optional<Float> fixedRange() {
        return fixedRange;
    }

    public float getRange(float volume) {
        return fixedRange.orElse(volume > 1.0F ? 16.0F * volume : 16.0F);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof SoundEvent sound
                && location.equals(sound.location)
                && fixedRange.equals(sound.fixedRange);
    }

    @Override
    public int hashCode() {
        return Objects.hash(location, fixedRange);
    }

    @Override
    public String toString() {
        return fixedRange.map(r -> "SoundEvent[" + location + ", range=" + r + "]")
                .orElseGet(() -> "SoundEvent[" + location + "]");
    }
}

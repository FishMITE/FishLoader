package net.minecraft.advancements.criterion;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

public final class MinMaxBounds {
    private MinMaxBounds() {}

    public record Ints(Optional<Integer> min, Optional<Integer> max) {
        public static final Ints ANY = new Ints(Optional.empty(), Optional.empty());

        private static final Codec<Ints> RECORD_CODEC = RecordCodecBuilder.<Ints>create(i -> i.group(
                Codec.INT.optionalFieldOf("min").forGetter(Ints::min),
                Codec.INT.optionalFieldOf("max").forGetter(Ints::max)
        ).apply(i, Ints::new)).validate(b -> b.min.isPresent() && b.max.isPresent() && b.min.get() > b.max.get()
                ? DataResult.error(() -> "Min cannot be greater than max: " + b.min.get() + " > " + b.max.get())
                : DataResult.success(b));

        public static final Codec<Ints> CODEC = Codec.either(Codec.INT, RECORD_CODEC).xmap(
                e -> e.map(Ints::exactly, b -> b),
                b -> b.min.isPresent() && b.min.equals(b.max) ? Either.left(b.min.get()) : Either.right(b)
        );

        public static Ints exactly(int value) { return new Ints(Optional.of(value), Optional.of(value)); }
        public static Ints between(int min, int max) { return new Ints(Optional.of(min), Optional.of(max)); }
        public static Ints atLeast(int min) { return new Ints(Optional.of(min), Optional.empty()); }
        public static Ints atMost(int max) { return new Ints(Optional.empty(), Optional.of(max)); }

        public boolean isAny() { return min.isEmpty() && max.isEmpty(); }

        public boolean matches(int value) {
            return (min.isEmpty() || value >= min.get()) && (max.isEmpty() || value <= max.get());
        }

        public boolean matchesSqr(long value) {
            return (min.isEmpty() || (long) min.get() * min.get() <= value)
                    && (max.isEmpty() || (long) max.get() * max.get() >= value);
        }
    }

    public record Doubles(Optional<Double> min, Optional<Double> max) {
        public static final Doubles ANY = new Doubles(Optional.empty(), Optional.empty());

        private static final Codec<Doubles> RECORD_CODEC = RecordCodecBuilder.<Doubles>create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("min").forGetter(Doubles::min),
                Codec.DOUBLE.optionalFieldOf("max").forGetter(Doubles::max)
        ).apply(i, Doubles::new)).validate(b -> b.min.isPresent() && b.max.isPresent() && b.min.get() > b.max.get()
                ? DataResult.error(() -> "Min cannot be greater than max: " + b.min.get() + " > " + b.max.get())
                : DataResult.success(b));

        public static final Codec<Doubles> CODEC = Codec.either(Codec.DOUBLE, RECORD_CODEC).xmap(
                e -> e.map(Doubles::exactly, b -> b),
                b -> b.min.isPresent() && b.min.equals(b.max) ? Either.left(b.min.get()) : Either.right(b)
        );

        public static Doubles exactly(double value) { return new Doubles(Optional.of(value), Optional.of(value)); }
        public static Doubles between(double min, double max) { return new Doubles(Optional.of(min), Optional.of(max)); }
        public static Doubles atLeast(double min) { return new Doubles(Optional.of(min), Optional.empty()); }
        public static Doubles atMost(double max) { return new Doubles(Optional.empty(), Optional.of(max)); }

        public boolean isAny() { return min.isEmpty() && max.isEmpty(); }

        public boolean matches(double value) {
            return (min.isEmpty() || value >= min.get()) && (max.isEmpty() || value <= max.get());
        }

        public boolean matchesSqr(double value) {
            return (min.isEmpty() || min.get() * min.get() <= value)
                    && (max.isEmpty() || max.get() * max.get() >= value);
        }
    }
}

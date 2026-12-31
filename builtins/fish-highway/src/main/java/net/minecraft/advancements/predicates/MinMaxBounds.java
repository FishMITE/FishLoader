package net.minecraft.advancements.predicates;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class MinMaxBounds {
    private MinMaxBounds() {}

    private static final Codec<Integer> INTEGER = Codec.of(Codec.INT, Codec.DOUBLE.comapFlatMap(value ->
            value == value.intValue() ? DataResult.success(value.intValue())
                    : DataResult.error(() -> "Expected an integer bound"), Integer::doubleValue));
    private static final Codec<Double> FINITE = Codec.DOUBLE.validate(value -> Double.isFinite(value)
            ? DataResult.success(value) : DataResult.error(() -> "Expected a finite bound"));

    private static <T> Codec<Map<String, T>> bounds(Codec<T> codec) {
        return Codec.unboundedMap(Codec.STRING, codec).validate(map ->
                map.keySet().stream().allMatch(key -> key.equals("min") || key.equals("max"))
                        ? DataResult.success(map) : DataResult.error(() -> "Expected only min and max in bounds"));
    }

    private static <T> Map<String, T> fields(Optional<T> min, Optional<T> max) {
        var result = new LinkedHashMap<String, T>();
        min.ifPresent(value -> result.put("min", value));
        max.ifPresent(value -> result.put("max", value));
        return result;
    }

    public record Ints(Optional<Integer> min, Optional<Integer> max) {
        public static final Ints ANY = new Ints(Optional.empty(), Optional.empty());

        private static final Codec<Ints> RECORD_CODEC = bounds(INTEGER).xmap(
                map -> new Ints(Optional.ofNullable(map.get("min")), Optional.ofNullable(map.get("max"))),
                b -> fields(b.min, b.max)).validate(b -> b.min.isPresent() && b.max.isPresent() && b.min.get() > b.max.get()
                ? DataResult.error(() -> "Min cannot be greater than max: " + b.min.get() + " > " + b.max.get())
                : DataResult.success(b));

        public static final Codec<Ints> CODEC = Codec.either(INTEGER, RECORD_CODEC).xmap(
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

        private static final Codec<Doubles> RECORD_CODEC = bounds(FINITE).xmap(
                map -> new Doubles(Optional.ofNullable(map.get("min")), Optional.ofNullable(map.get("max"))),
                b -> fields(b.min, b.max)).validate(b -> b.min.isPresent() && b.max.isPresent() && b.min.get() > b.max.get()
                ? DataResult.error(() -> "Min cannot be greater than max: " + b.min.get() + " > " + b.max.get())
                : DataResult.success(b));

        public static final Codec<Doubles> CODEC = Codec.either(FINITE, RECORD_CODEC).xmap(
                e -> e.map(Doubles::exactly, b -> b),
                b -> b.min.isPresent() && b.min.equals(b.max) ? Either.left(b.min.get()) : Either.right(b)
        );

        public static Doubles exactly(double value) { return new Doubles(Optional.of(value), Optional.of(value)); }
        public static Doubles between(double min, double max) { return new Doubles(Optional.of(min), Optional.of(max)); }
        public static Doubles atLeast(double min) { return new Doubles(Optional.of(min), Optional.empty()); }
        public static Doubles atMost(double max) { return new Doubles(Optional.empty(), Optional.of(max)); }

        public boolean isAny() { return min.isEmpty() && max.isEmpty(); }

        /** Compare at the precision used by the stored component, including exact decimal bounds. */
        public boolean matches(float value) {
            return (min.isEmpty() || value >= min.get().floatValue())
                    && (max.isEmpty() || value <= max.get().floatValue());
        }

        public boolean matches(double value) {
            return (min.isEmpty() || value >= min.get()) && (max.isEmpty() || value <= max.get());
        }

        public boolean matchesSqr(double value) {
            return (min.isEmpty() || min.get() * min.get() <= value)
                    && (max.isEmpty() || max.get() * max.get() >= value);
        }
    }
}

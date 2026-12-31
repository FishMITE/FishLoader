package org.moddedmite.fishloader.builtin.resource.api;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import net.minecraft.util.FishUtil;

/** Registry-independent portion of ExtraCodecs shared by pack versions and Highway. */
public final class ResourceCodecs {
    private ResourceCodecs() {}

    public static final Codec<Pattern> PATTERN = Codec.STRING.comapFlatMap(pattern -> {
        try {
            return DataResult.success(Pattern.compile(pattern));
        } catch (PatternSyntaxException e) {
            return DataResult.error(() -> "Invalid regex pattern '" + pattern + "': " + e.getMessage());
        }
    }, Pattern::pattern);

    public static final Codec<Integer> NON_NEGATIVE_INT = intRangeWithMessage(0, Integer.MAX_VALUE, n -> "Value must be non-negative: " + n);

    private static Codec<Integer> intRangeWithMessage(int minInclusive, int maxInclusive, Function<Integer, String> error) {
        return Codec.INT
            .validate(
                value -> value.compareTo(minInclusive) >= 0 && value.compareTo(maxInclusive) <= 0
                    ? DataResult.success(value)
                    : DataResult.error(() -> error.apply(value))
            );
    }

    public static Codec<Integer> intRange(int minInclusive, int maxInclusive) {
        return intRangeWithMessage(minInclusive, maxInclusive, n -> "Value must be within range [" + minInclusive + ";" + maxInclusive + "]: " + n);
    }

    public static <P, I> Codec<I> intervalCodec(
        Codec<P> pointCodec,
        String lowerBoundName,
        String upperBoundName,
        BiFunction<P, P, DataResult<I>> makeInterval,
        Function<I, P> getMin,
        Function<I, P> getMax
    ) {
        Codec<I> arrayCodec = Codec.list(pointCodec).comapFlatMap(list -> FishUtil.fixedSize((List<P>)list, 2).flatMap(l -> {
            P min = l.get(0);
            P max = l.get(1);
            return makeInterval.apply(min, max);
        }), p -> List.of(getMin.apply((I)p), getMax.apply((I)p)));
        Codec<I> objectCodec = RecordCodecBuilder.<Pair<P, P>>create(
                i -> i.group(pointCodec.fieldOf(lowerBoundName).forGetter(Pair::getFirst), pointCodec.fieldOf(upperBoundName).forGetter(Pair::getSecond))
                    .apply(i, Pair::of)
            )
            .comapFlatMap(p -> makeInterval.apply((P)p.getFirst(), (P)p.getSecond()), i -> Pair.of(getMin.apply((I)i), getMax.apply((I)i)));
        Codec<I> arrayOrObjectCodec = Codec.withAlternative(arrayCodec, objectCodec);
        return Codec.either(pointCodec, arrayOrObjectCodec)
            .comapFlatMap(either -> either.map(min -> makeInterval.apply((P)min, (P)min), DataResult::success), p -> {
                P min = getMin.apply((I)p);
                P max = getMax.apply((I)p);
                return Objects.equals(min, max) ? Either.left(min) : Either.right((I)p);
            });
    }

    public static <E> Codec<List<E>> compactListCodec(Codec<E> elementCodec) {
        return compactListCodec(elementCodec, elementCodec.listOf());
    }

    public static <E> Codec<List<E>> compactListCodec(Codec<E> elementCodec, Codec<List<E>> listCodec) {
        return Codec.either(listCodec, elementCodec)
            .xmap(e -> e.map(l -> l, List::of), v -> v.size() == 1 ? Either.right(v.getFirst()) : Either.left((List<E>)v));
    }
}

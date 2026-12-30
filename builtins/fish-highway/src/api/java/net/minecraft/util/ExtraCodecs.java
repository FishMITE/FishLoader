package net.minecraft.util;

import com.mojang.serialization.*;
import org.moddedmite.fishloader.builtin.resource.api.ResourceCodecs;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.function.BiFunction;
import com.mojang.serialization.Codec.ResultFunction;
import com.mojang.datafixers.util.Pair;
import java.util.function.Function;
import java.util.stream.Stream;

import net.minecraft.resources.Identifier;

import net.minecraft.core.HolderSet;

public class ExtraCodecs {
    public static final Codec<Pattern> PATTERN = Codec.STRING.comapFlatMap(pattern -> {
        try {
            return DataResult.success(Pattern.compile(pattern));
        } catch (PatternSyntaxException e) {
            return DataResult.error(() -> "Invalid regex pattern '" + pattern + "': " + e.getMessage());
        }
    }, Pattern::pattern);
    public static final Codec<Integer> NON_NEGATIVE_INT = ResourceCodecs.NON_NEGATIVE_INT;

    public static Codec<Integer> intRange(int minInclusive, int maxInclusive) {
        return ResourceCodecs.intRange(minInclusive, maxInclusive);
    }

    public static <T> Codec<HolderSet<T>> nonEmptyHolderSet(Codec<HolderSet<T>> listCodec) {
        return listCodec.validate(
            // Neo: only test holdersets which are resolvable before tags are loaded
            list -> list.isImmediatelyResolvable() && list.unwrap().right().filter(List::isEmpty).isPresent() ? DataResult.error(() -> "List must have contents") : DataResult.success(list)
        );
    }

    public static final Codec<ExtraCodecs.TagOrElementLocation> TAG_OR_ELEMENT_ID = Codec.STRING
        .comapFlatMap(
            name -> name.startsWith("#")
                ? Identifier.read(name.substring(1)).map(id -> new ExtraCodecs.TagOrElementLocation(id, true))
                : Identifier.read(name).map(id -> new ExtraCodecs.TagOrElementLocation(id, false)),
            ExtraCodecs.TagOrElementLocation::decoratedId
        );

    public record TagOrElementLocation(Identifier id, boolean tag) {
        @Override
        public String toString() {
            return this.decoratedId();
        }

        private String decoratedId() {
            return this.tag ? "#" + this.id : this.id.toString();
        }
    }
    public static <P, I> Codec<I> intervalCodec(
        Codec<P> pointCodec,
        String lowerBoundName,
        String upperBoundName,
        BiFunction<P, P, DataResult<I>> makeInterval,
        Function<I, P> getMin,
        Function<I, P> getMax
    ) {
        return ResourceCodecs.intervalCodec(pointCodec, lowerBoundName, upperBoundName, makeInterval, getMin, getMax);
    }

    public static <E> Codec<List<E>> compactListCodec(Codec<E> elementCodec) {
        return ResourceCodecs.compactListCodec(elementCodec, elementCodec.listOf());
    }

    public static <E> Codec<List<E>> compactListCodec(Codec<E> elementCodec, Codec<List<E>> listCodec) {
        return ResourceCodecs.compactListCodec(elementCodec, listCodec);
    }

    public static <E> MapCodec<E> retrieveContext(Function<DynamicOps<?>, DataResult<E>> getter) {
        class ContextRetrievalCodec extends MapCodec<E> {
            @Override
            public <T> RecordBuilder<T> encode(E input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return prefix;
            }

            @Override
            public <T> DataResult<E> decode(DynamicOps<T> ops, MapLike<T> input) {
                return getter.apply(ops);
            }

            @Override
            public String toString() {
                return "ContextRetrievalCodec[" + getter + "]";
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.empty();
            }
        }

        return new ContextRetrievalCodec();
    }

    public static <E> Codec<E> overrideLifecycle(Codec<E> codec, Function<E, Lifecycle> decodeLifecycle, Function<E, Lifecycle> encodeLifecycle) {
        return codec.mapResult(new ResultFunction<E>() {
            @Override
            public <T> DataResult<Pair<E, T>> apply(DynamicOps<T> ops, T input, DataResult<Pair<E, T>> a) {
                return a.result().map(r -> a.setLifecycle(decodeLifecycle.apply(r.getFirst()))).orElse(a);
            }

            @Override
            public <T> DataResult<T> coApply(DynamicOps<T> ops, E input, DataResult<T> t) {
                return t.setLifecycle(encodeLifecycle.apply(input));
            }

            @Override
            public String toString() {
                return "WithLifecycle[" + decodeLifecycle + " " + encodeLifecycle + "]";
            }
        });
    }

    public static <E> Codec<E> overrideLifecycle(Codec<E> codec, Function<E, Lifecycle> lifecycleGetter) {
        return overrideLifecycle(codec, lifecycleGetter, lifecycleGetter);
    }

}

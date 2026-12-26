package net.neoforged.neoforge.registries.datamaps;

import com.mojang.datafixers.util.Either;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

/** Inputs may be shared by every member of a tag. Never mutate them. */
@FunctionalInterface
public interface DataMapValueMerger<R, T> {
    T merge(Registry<R> registry, Either<TagKey<R>, ResourceKey<R>> first, T previous,
            Either<TagKey<R>, ResourceKey<R>> second, T incoming);

    static <T, R> DataMapValueMerger<R, T> defaultMerger() {
        return (registry, a, old, b, value) -> value;
    }

    static <T, R> DataMapValueMerger<R, List<T>> listMerger() {
        return wrappedListMerger(Function.identity(), Function.identity());
    }

    static <T, R> DataMapValueMerger<R, Set<T>> setMerger() {
        return wrappedSetMerger(Function.identity(), Function.identity());
    }

    static <K, V, R> DataMapValueMerger<R, Map<K, V>> mapMerger() {
        return wrappedMapMerger(Function.identity(), Function.identity());
    }

    static <T, R, E> DataMapValueMerger<R, T> wrappedListMerger(Function<T, List<E>> read, Function<List<E>, T> write) {
        return (registry, a, old, b, value) -> {
            var result = new ArrayList<>(read.apply(old));
            result.addAll(read.apply(value));
            return write.apply(List.copyOf(result));
        };
    }

    static <T, R, E> DataMapValueMerger<R, T> wrappedSetMerger(Function<T, Set<E>> read, Function<Set<E>, T> write) {
        return (registry, a, old, b, value) -> {
            var result = new LinkedHashSet<>(read.apply(old));
            result.addAll(read.apply(value));
            return write.apply(Collections.unmodifiableSet(result));
        };
    }

    static <T, K, V, R> DataMapValueMerger<R, T> wrappedMapMerger(Function<T, Map<K, V>> read, Function<Map<K, V>, T> write) {
        return (registry, a, old, b, value) -> {
            var result = new LinkedHashMap<>(read.apply(old));
            result.putAll(read.apply(value));
            return write.apply(Collections.unmodifiableMap(result));
        };
    }
}

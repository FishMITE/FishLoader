package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.advancements.predicates.MinMaxBounds.Ints;

/** Each contains clause is existential. Counts are independent and include every matching entry. */
public record CollectionPredicate<P>(List<P> contains, List<Count<P>> count, Ints size) {
    public record Count<P>(P test, Ints count) {}

    public CollectionPredicate {
        contains = List.copyOf(contains);
        count = List.copyOf(count);
        if (contains.size() > 256 || count.size() > 256) throw new IllegalArgumentException("Too many collection clauses");
    }

    public static <P> CollectionPredicate<P> containing(P value) {
        return new CollectionPredicate<>(List.of(value), List.of(), Ints.ANY);
    }

    public static <P> Codec<CollectionPredicate<P>> codec(Codec<P> element) {
        Codec<Count<P>> rule = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
                element.fieldOf("test").forGetter(Count::test),
                Ints.CODEC.fieldOf("count").forGetter(Count::count)
        ).apply(i, Count::new)));
        return PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
                element.listOf(0, 256).optionalFieldOf("contains", List.of()).forGetter(CollectionPredicate::contains),
                rule.listOf(0, 256).optionalFieldOf("count", List.of()).forGetter(CollectionPredicate::count),
                Ints.CODEC.optionalFieldOf("size", Ints.ANY).forGetter(CollectionPredicate::size)
        ).apply(i, CollectionPredicate::new)));
    }

    public <T> boolean test(Collection<T> entries, BiPredicate<P,T> matches) {
        if (!size.matches(entries.size())) return false;
        for (var predicate : contains)
            if (entries.stream().noneMatch(v -> matches.test(predicate, v))) return false;
        for (var rule : count) {
            int found = 0;
            for (var entry : entries) if (matches.test(rule.test, entry)) found++;
            if (!rule.count.matches(found)) return false;
        }
        return true;
    }
}

package net.neoforged.neoforge.common.data;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/** Retains the BiConsumer entrypoint used by existing loot and advancement providers. */
@FunctionalInterface
public interface ConditionalOutput<T> extends BiConsumer<Identifier, T> {
    void accept(Identifier id, T value, List<ICondition> conditions);

    @Override default void accept(Identifier id, T value) { accept(id, value, List.of()); }

    static <T> ConditionalOutput<T> withConditions(BiConsumer<Identifier,T> output, ICondition... conditions) {
        var inherited = List.of(conditions);
        if (!(output instanceof ConditionalOutput<T> target)) {
            if (!inherited.isEmpty()) throw new UnsupportedOperationException("Output cannot carry conditions");
            return (id, value, extra) -> {
                if (!extra.isEmpty()) throw new UnsupportedOperationException("Output cannot carry conditions");
                output.accept(id, value);
            };
        }
        return (id, value, extra) -> target.accept(id, value, Stream.concat(inherited.stream(), extra.stream()).toList());
    }
}

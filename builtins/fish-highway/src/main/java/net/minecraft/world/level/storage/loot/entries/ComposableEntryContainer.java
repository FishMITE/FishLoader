package net.minecraft.world.level.storage.loot.entries;

import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.world.level.storage.loot.LootContext;

@FunctionalInterface
public interface ComposableEntryContainer {
    ComposableEntryContainer ALWAYS_FALSE = (ctx, out) -> false;
    ComposableEntryContainer ALWAYS_TRUE = (ctx, out) -> true;

    boolean expand(LootContext context, Consumer<LootPoolEntry> output);

    default ComposableEntryContainer and(ComposableEntryContainer other) {
        Objects.requireNonNull(other);
        return (ctx, out) -> expand(ctx, out) && other.expand(ctx, out);
    }

    default ComposableEntryContainer or(ComposableEntryContainer other) {
        Objects.requireNonNull(other);
        return (ctx, out) -> expand(ctx, out) || other.expand(ctx, out);
    }
}

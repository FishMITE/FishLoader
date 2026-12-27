package net.minecraft.stats;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.StatBase;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;

/** Runtime lookup for statistics registered in {@code BuiltInRegistries.CUSTOM_STAT}. */
public final class CustomStats {
    private static volatile Map<Identifier, StatBase> stats = Map.of();

    private CustomStats() {}

    public static void bind(Map<Identifier, StatBase> bound) {
        stats = Map.copyOf(bound);
    }

    public static StatBase get(Identifier id) {
        Objects.requireNonNull(id, "id");
        StatBase stat = stats.get(id);
        if (stat == null) {
            throw new IllegalArgumentException("Unregistered custom stat " + id);
        }
        return stat;
    }

    public static StatBase get(Holder<Identifier> holder) {
        return get(Objects.requireNonNull(holder, "holder").value());
    }

    public static Optional<StatBase> getOptional(Identifier id) {
        return id == null ? Optional.empty() : Optional.ofNullable(stats.get(id));
    }
}

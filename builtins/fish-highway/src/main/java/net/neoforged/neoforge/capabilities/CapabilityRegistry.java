package net.neoforged.neoforge.capabilities;

import java.util.*;
import net.minecraft.resources.Identifier;

public final class CapabilityRegistry<C> {
    @FunctionalInterface
    public interface CapabilityConstructor<C> {
        C create(Identifier name, Class<?> typeClass, Class<?> contextClass);
    }

    private record Entry<C>(C value, Class<?> type, Class<?> context) {}
    private final Map<Identifier, Entry<C>> entries = new LinkedHashMap<>();
    private final CapabilityConstructor<C> factory;

    public CapabilityRegistry(CapabilityConstructor<C> factory) {
        this.factory = Objects.requireNonNull(factory);
    }

    public synchronized C create(Identifier name, Class<?> type, Class<?> context) {
        Objects.requireNonNull(name);
        Objects.requireNonNull(type);
        Objects.requireNonNull(context);
        var entry = entries.computeIfAbsent(name, id ->
                new Entry<>(Objects.requireNonNull(factory.create(id, type, context)), type, context));
        if (entry.type != type || entry.context != context) {
            throw new IllegalStateException("Conflicting capability " + name + ": registered "
                    + entry.type + "/" + entry.context + ", requested " + type + "/" + context);
        }
        return entry.value;
    }

    public synchronized List<C> getAll() {
        return entries.values().stream().map(Entry::value).toList();
    }
}

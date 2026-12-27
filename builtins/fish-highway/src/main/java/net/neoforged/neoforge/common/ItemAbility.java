package net.neoforged.neoforge.common;

import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;

/** Interned action names. Mods should use namespaced names. */
public final class ItemAbility {
    private static final ConcurrentHashMap<String, ItemAbility> ACTIONS = new ConcurrentHashMap<>();
    private final String name;

    private ItemAbility(String name) { this.name = name; }

    public static ItemAbility get(String name) {
        if (name.isBlank()) throw new IllegalArgumentException("Blank item ability");
        return ACTIONS.computeIfAbsent(name, ItemAbility::new);
    }

    public static Collection<ItemAbility> getActions() {
        return Collections.unmodifiableCollection(ACTIONS.values());
    }

    public String name() { return name; }
    @Override public String toString() { return "ItemAbility[" + name + "]"; }
}

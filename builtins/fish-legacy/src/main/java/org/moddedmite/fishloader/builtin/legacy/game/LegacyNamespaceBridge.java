package org.moddedmite.fishloader.builtin.legacy.game;

import net.minecraft.Block;
import net.minecraft.Item;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

import java.util.IdentityHashMap;

/** Preserve the old write-once view without changing registry keys or initializing the game. */
public final class LegacyNamespaceBridge {
    private static final IdentityHashMap<Object, String> overrides = new IdentityHashMap<>();

    private LegacyNamespaceBridge() {}

    public static String get(Object value) {
        if (overrides.containsKey(value)) return overrides.get(value);
        String namespace = registeredNamespace(value);
        return namespace == null ? "Minecraft" : namespace;
    }

    public static boolean isSet(Object value) {
        return overrides.containsKey(value) || registeredNamespace(value) != null;
    }

    public static void set(Object value, String namespace) {
        // A factory can call the old setter before its registry key has been published.
        boolean claimed = value instanceof Block block ? LegacyBindings.of(Block.class).claimed(block.blockID)
                : LegacyBindings.of(Item.class).claimed(((Item) value).itemID);
        if (claimed || isSet(value)) throw new IllegalStateException("Tried to set a locked field");
        overrides.put(value, namespace);
    }

    private static String registeredNamespace(Object value) {
        var name = value instanceof Block block ? LegacyBindings.of(Block.class).modKey(block)
                : LegacyBindings.of(Item.class).modKey((Item) value);
        return name == null ? null : name.getNamespace();
    }
}

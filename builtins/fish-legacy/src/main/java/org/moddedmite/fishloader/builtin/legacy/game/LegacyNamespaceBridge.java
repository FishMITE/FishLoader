package org.moddedmite.fishloader.builtin.legacy.game;

import net.minecraft.Block;
import net.minecraft.Item;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;


/** Preserve the old write-once view without changing registry keys or initializing the game. */
public final class LegacyNamespaceBridge {
    private LegacyNamespaceBridge() {}

    public static String get(Object value) {
        String namespace = registeredNamespace(value);
        return namespace == null ? "Minecraft" : namespace;
    }

    public static boolean isSet(Object value) {
        return registeredNamespace(value) != null;
    }

    public static void set(Object value, String namespace) {
        // Kept for binary compatibility. Identity comes only from the modern registry key.
    }

    private static String registeredNamespace(Object value) {
        var name = value instanceof Block block ? LegacyBindings.of(Block.class).modKey(block)
                : LegacyBindings.of(Item.class).modKey((Item) value);
        return name == null ? null : name.getNamespace();
    }
}

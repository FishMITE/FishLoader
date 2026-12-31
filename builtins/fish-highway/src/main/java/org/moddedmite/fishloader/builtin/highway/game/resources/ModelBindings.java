package org.moddedmite.fishloader.builtin.highway.game.resources;

import java.util.*;

/** R196 draw-stage icons for layered bows. */
public final class ModelBindings {
    private static final Map<net.minecraft.Item, String> bows = new IdentityHashMap<>();
    public static void bindBow(net.minecraft.Item item, String directory) { bows.put(item, directory); }
    public static boolean layeredBow(net.minecraft.Item item) { return bows.containsKey(item); }

    private ModelBindings() {}

    public static Map<net.minecraft.Item, String> bows() { return Collections.unmodifiableMap(bows); }
}

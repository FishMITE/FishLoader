package org.moddedmite.fishloader.builtin.highway.game;

import java.util.*;
import net.minecraft.resources.Identifier;

/** Common-side opt-in. Only client atlas reloads consume these keys. */
public final class ModelBindings {
    static final Set<Identifier> blocks = new TreeSet<>();
    static final Set<Identifier> items = new TreeSet<>();
    static final Map<net.minecraft.Item, String> bows = new IdentityHashMap<>();
    public static void bindBow(net.minecraft.Item item, String directory) { bows.put(item, directory); }
    public static boolean layeredBow(net.minecraft.Item item) { return bows.containsKey(item); }

    private ModelBindings() {}

    public static void bindBlock(Identifier id) { blocks.add(id); }
    public static void bindItem(Identifier id) { items.add(id); }
}

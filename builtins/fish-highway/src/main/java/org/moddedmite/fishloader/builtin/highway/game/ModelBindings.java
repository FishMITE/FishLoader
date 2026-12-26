package org.moddedmite.fishloader.builtin.highway.game;

import java.util.*;
import net.minecraft.resources.Identifier;

/** Common-side opt-in. Only client atlas reloads consume these keys. */
public final class ModelBindings {
    static final Set<Identifier> blocks = new TreeSet<>();
    static final Set<Identifier> items = new TreeSet<>();
    private ModelBindings() {}

    public static void bindBlock(Identifier id) { blocks.add(id); }
    public static void bindItem(Identifier id) { items.add(id); }
}

package org.moddedmite.fishloader.builtin.highway.game;

import java.util.*;
import net.minecraft.resources.Identifier;

public final class SoundBindings {
    static final Set<String> namespaces = new TreeSet<>();
    private SoundBindings() {}

    public static void enable(String namespace) {
        if (!Identifier.isValidNamespace(namespace) || Set.of("", ".", "..").contains(namespace))
            throw new IllegalArgumentException("Invalid sound namespace " + namespace);
        namespaces.add(namespace);
    }
}

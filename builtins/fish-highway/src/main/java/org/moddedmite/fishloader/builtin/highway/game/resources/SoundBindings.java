package org.moddedmite.fishloader.builtin.highway.game.resources;

import java.util.*;
import net.minecraft.resources.Identifier;

public final class SoundBindings {
    private static final Set<String> namespaces = new TreeSet<>();
    private SoundBindings() {}

    public static Set<String> namespaces() { return Collections.unmodifiableSet(namespaces); }

    public static void enable(String namespace) {
        if (!Identifier.isValidNamespace(namespace) || Set.of("", ".", "..").contains(namespace))
            throw new IllegalArgumentException("Invalid sound namespace " + namespace);
        namespaces.add(namespace);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

public final class RegistrySerialization {
    private RegistrySerialization() {}

    /** Disk keys must be canonical even though the convenience parser accepts bare paths. */
    public static Identifier parse(String value) {
        var name = Identifier.tryParse(value);
        if (name == null || name.getPath().isEmpty() || !name.toString().equals(value)) {
            throw new MissingRegistryEntryException("Expected a full namespace:path, got " + value);
        }
        return name;
    }

    public static <T> T resolve(Registry<T> registry, String value) {
        var name = parse(value);
        T entry = registry.getOptional(name).orElse(null);
        if (entry == null) {
            throw new MissingRegistryEntryException("Missing entry " + name + " in " + registry.key().identifier());
        }
        return entry;
    }
}

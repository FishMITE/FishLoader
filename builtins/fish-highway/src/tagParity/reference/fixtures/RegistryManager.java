package net.neoforged.neoforge.registries;

import net.minecraft.resources.ResourceKey;

/** Only the shared demo registry has a negotiated element order in this test. */
public final class RegistryManager {
    public static void assertIsSyncedBuiltInRegistry(ResourceKey<?> key) {
        if (!key.identifier().toString().equals("demo:registry")) throw new AssertionError(key);
    }
}

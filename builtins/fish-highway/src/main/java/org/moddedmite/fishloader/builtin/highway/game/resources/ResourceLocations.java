package org.moddedmite.fishloader.builtin.highway.game.resources;

import net.minecraft.ResourceLocation;
import net.minecraft.resources.Identifier;

/** Keep MITE's file verification and game classes out of the shared identifier API. */
public final class ResourceLocations {
    private ResourceLocations() {}

    public static ResourceLocation toResourceLocation(Identifier id) {
        // MITE's single-string constructor loses one-character namespaces.
        String namespace = id.getNamespace();
        String path = id.getPath();
        if (namespace.isEmpty() || namespace.equals(".") || namespace.equals("..")) {
            throw new IllegalArgumentException("Invalid resource domain: " + id);
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("Invalid resource path: " + id);
            }
        }
        return new ResourceLocation(namespace, path);
    }

    public static Identifier fromResourceLocation(ResourceLocation location) {
        return Identifier.fromNamespaceAndPath(location.getResourceDomain(), location.getResourcePath());
    }
}

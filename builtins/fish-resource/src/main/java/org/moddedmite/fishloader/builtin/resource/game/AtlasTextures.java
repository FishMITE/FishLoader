package org.moddedmite.fishloader.builtin.resource.game;

import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackSource;

/** Select a sprite path before R196 looks up the image and its matching animation metadata. */
public final class AtlasTextures {
    private AtlasTextures() {}

    public static ResourceLocation sprite(String name, boolean verify) {
        // R196's string constructor discards one-character namespaces.
        if (name.indexOf(':') == 1) return new ResourceLocation(name.substring(0, 1), name.substring(2), verify);
        return new ResourceLocation(name, verify);
    }

    public static ResourceLocation resolve(ResourceManager manager, ResourceLocation original) {
        String domain = original.getResourceDomain();
        if (!(manager instanceof ClientPackSource source)) return original;
        String path = original.getResourcePath();
        String modern;
        if (path.startsWith("textures/items/")) modern = "textures/item/" + path.substring("textures/items/".length());
        else if (path.startsWith("textures/blocks/")) modern = "textures/block/" + path.substring("textures/blocks/".length());
        else return original;

        var modernId = Identifier.tryBuild(domain, modern);
        if (modernId == null) return original;
        var resources = source.fishloader$clientResources();
        var candidate = resources.getResource(modernId);
        if (candidate.isEmpty()) return original;
        var legacy = resources.getResource(modernId.withPath(path));
        // Both paths have already passed their own filters. Prefer modern only on a tie.
        if (legacy.isPresent() && candidate.get().source() != legacy.get().source()) {
            for (var pack : resources.listPacks().toList()) {
                if (pack == candidate.get().source()) return original;
                if (pack == legacy.get().source()) break;
            }
        }
        return new ResourceLocation(domain, modern, false);
    }
}

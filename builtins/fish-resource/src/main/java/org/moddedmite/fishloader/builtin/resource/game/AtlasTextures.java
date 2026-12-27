package org.moddedmite.fishloader.builtin.resource.game;

import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.ResourcePack;

import java.util.List;

/** Select a sprite path before R196 looks up the image and its matching animation metadata. */
public final class AtlasTextures {
    public interface PackSource {
        List<ResourcePack> fishloader$atlasPacks(String domain);
    }

    private AtlasTextures() {}

    public static ResourceLocation sprite(String name, boolean verify) {
        // R196's string constructor discards one-character namespaces.
        if (name.indexOf(':') == 1) return new ResourceLocation(name.substring(0, 1), name.substring(2), verify);
        return new ResourceLocation(name, verify);
    }

    public static ResourceLocation resolve(ResourceManager manager, ResourceLocation original) {
        String domain = original.getResourceDomain();
        String particle = "textures/blocks/__fish_particle/";
        if (original.getResourcePath().startsWith(particle))
            return new ResourceLocation(domain, "textures/particle/" + original.getResourcePath().substring(particle.length()), false);
        if ("minecraft".equals(domain) || !(manager instanceof PackSource source)) return original;
        String path = original.getResourcePath();
        String modern;
        if (path.startsWith("textures/items/")) modern = "textures/item/" + path.substring("textures/items/".length());
        else if (path.startsWith("textures/blocks/")) modern = "textures/block/" + path.substring("textures/blocks/".length());
        else return original;

        var candidate = new ResourceLocation(domain, modern, false);
        for (var pack : source.fishloader$atlasPacks(domain)) {
            if (pack.resourceExists(candidate)) return candidate;
            if (pack.resourceExists(original)) return original;
        }
        return original;
    }
}

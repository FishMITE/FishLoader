package org.moddedmite.fishloader.builtin.resource.game.mixin;

import net.minecraft.Resource;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.TextureMap;
import org.moddedmite.fishloader.builtin.resource.game.AtlasTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TextureMap.class)
public abstract class TextureMapMixin {
    @Redirect(method = "loadTextureAtlas", at = @At(value = "NEW",
            target = "(Ljava/lang/String;Z)Lnet/minecraft/ResourceLocation;"), require = 1)
    private ResourceLocation fishloader$sprite(String name, boolean verify) {
        return AtlasTextures.sprite(name, verify);
    }

    @Redirect(method = "loadTextureAtlas", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ResourceManager;getResource(Lnet/minecraft/ResourceLocation;)Lnet/minecraft/Resource;"),
            require = 1)
    private Resource fishloader$texture(ResourceManager manager, ResourceLocation location) {
        return manager.getResource(AtlasTextures.resolve(manager, location));
    }
}

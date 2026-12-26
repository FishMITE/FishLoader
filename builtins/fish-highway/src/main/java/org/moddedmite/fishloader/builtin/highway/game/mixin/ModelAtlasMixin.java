package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.ClientModels;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(TextureMap.class)
public abstract class ModelAtlasMixin {
    @Unique private Runnable highway$publishModels;

    @Inject(method = "loadTextureAtlas", at = @At("HEAD"))
    private void highway$register(ResourceManager manager, CallbackInfo ci) {
        var atlas = (TextureMap)(Object)this;
        highway$publishModels = ClientModels.prepare(manager, atlas.getTextureType() == 0, atlas, atlas::getAtlasSprite);
    }

    @Inject(method = "loadTextureAtlas", at = @At("RETURN"))
    private void highway$publish(ResourceManager manager, CallbackInfo ci) {
        highway$publishModels.run();
        highway$publishModels = null;
    }
}

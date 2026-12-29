package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.MeshRenderer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(RenderBlocks.class)
abstract class GeometryRender {
    @Shadow public IBlockAccess blockAccess;
    @Shadow private Icon overrideBlockTexture;

    @Inject(method = "renderBlockByRenderType", at = @At("HEAD"), cancellable = true)
    private void highway$world(Block block, int x, int y, int z, CallbackInfoReturnable<Boolean> ci) {
        if (blockAccess == null) return;
        var drawn = MeshRenderer.draw(
                block, blockAccess, x, y, z, 0, 1, overrideBlockTexture);
        if (drawn != null) ci.setReturnValue(drawn);
    }

    @Inject(method = "renderBlockAsItem", at = @At("HEAD"), cancellable = true)
    private void highway$item(Block block, int metadata, float light, CallbackInfo ci) {
        if (MeshRenderer.draw(
                block, null, 0, 0, 0, metadata, light, overrideBlockTexture) != null) ci.cancel();
    }
}

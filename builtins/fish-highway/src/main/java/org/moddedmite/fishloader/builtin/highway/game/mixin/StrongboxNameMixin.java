package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.TileEntity;
import net.minecraft.TileEntityStrongbox;
import net.minecraft.world.level.block.StrongboxBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TileEntityStrongbox.class)
abstract class StrongboxNameMixin extends TileEntity {
    @Inject(method = "getUnlocalizedInvName", at = @At("HEAD"), cancellable = true)
    private void highway$customStrongboxTitle(CallbackInfoReturnable<String> ci) {
        if (getBlockType() instanceof StrongboxBlock strongbox) {
            String key = strongbox.containerTitleKey();
            if (key != null && !key.isEmpty()) {
                ci.setReturnValue(key);
            }
        }
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Block.class)
public abstract class BlockModelMixin {
    @Inject(method = "getBlockTexture", at = @At("HEAD"), cancellable = true)
    private void highway$world(IBlockAccess view, int x, int y, int z, int side, CallbackInfoReturnable<Icon> ci) {
        var icon = ClientModels.world((Block)(Object)this, view, x, y, z, side);
        if (icon != null) ci.setReturnValue(icon);
    }

    @Inject(method = "getIcon", at = @At("HEAD"), cancellable = true)
    private void highway$inventory(int side, int metadata, CallbackInfoReturnable<Icon> ci) {
        var icon = ClientModels.inventory((Block)(Object)this, side);
        if (icon != null) ci.setReturnValue(icon);
    }

    @Inject(method = "colorMultiplier", at = @At("HEAD"), cancellable = true)
    private void fish$tint(IBlockAccess world, int x, int y, int z, CallbackInfoReturnable<Integer> ci) {
        var tint = net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.BlockTintSources.of((Block)(Object)this);
        if (tint != null) ci.setReturnValue(tint.color(world, x, y, z));
    }
}

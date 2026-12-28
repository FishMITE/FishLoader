package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.transfer.RangedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import org.moddedmite.fishloader.builtin.highway.game.transfer.InventoryTransfers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(BlockDropper.class)
abstract class DropperTransferMixin {
    @Inject(method = "dispense", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/TileEntityHopper;getInventoryAtLocation(Lnet/minecraft/World;DDD)Lnet/minecraft/IInventory;"),
            locals = LocalCapture.CAPTURE_FAILHARD, cancellable = true, require = 1)
    private void highway$dispense(World world, int x, int y, int z, CallbackInfo ci, BlockSourceImpl source,
                                  TileEntityDispenser tile, int index, ItemStack stack, int facing) {
        var target = InventoryTransfers.output(world, new BlockPos(x, y, z), facing, null);
        if (target == null) return;
        var slot = RangedResourceHandler.ofSingleIndex(VanillaContainerWrapper.of(tile), index);
        ResourceHandlerUtil.move(slot, target, item -> true, 1, null);
        ci.cancel();
    }
}

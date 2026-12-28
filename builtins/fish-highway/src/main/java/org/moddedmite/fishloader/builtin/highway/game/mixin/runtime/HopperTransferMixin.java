package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import org.moddedmite.fishloader.builtin.highway.game.transfer.InventoryTransfers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TileEntityHopper.class)
abstract class HopperTransferMixin implements InventoryTransfers.CachedHopper {
    @org.spongepowered.asm.mixin.Unique
    private final InventoryTransfers.Endpoints highway$transfer = new InventoryTransfers.Endpoints();

    public InventoryTransfers.Endpoints highway$endpoints() { return highway$transfer; }

    @Inject(method = "insertItemToInventory", at = @At("HEAD"), cancellable = true, require = 1)
    private void highway$push(CallbackInfoReturnable<Boolean> result) {
        var hopper = (TileEntityHopper) (Object) this;
        int face = BlockHopper.getDirectionFromMetadata(hopper.getBlockMetadata());
        var pos = new BlockPos(hopper.getX(), hopper.getY(), hopper.getZ());
        var target = InventoryTransfers.output(hopper.getWorldObj(), pos, face, hopper);
        if (target != null)
            result.setReturnValue(ResourceHandlerUtil.move(VanillaContainerWrapper.of(hopper), target,
                    item -> true, 1, null) == 1);
    }

    @Inject(method = "suckItemsIntoHopper", at = @At("HEAD"), cancellable = true, require = 1)
    private static void highway$pull(Hopper hopper, CallbackInfoReturnable<Boolean> result) {
        var world = hopper.getWorldObj();
        if (world == null || world.isRemote) return;
        double x = hopper.getXPos(), y = hopper.getYPos() + 1, z = hopper.getZPos();
        var pos = new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        var source = InventoryTransfers.target(world, pos, Direction.DOWN, x, y, z,
                hopper, true);
        if (source == null) return;
        var moved = ResourceHandlerUtil.moveFirst(source, VanillaContainerWrapper.of(hopper), item -> true, 1, null);
        if (moved != null) InventoryTransfers.reward(world, pos, moved.resource());
        result.setReturnValue(moved != null);
    }
}

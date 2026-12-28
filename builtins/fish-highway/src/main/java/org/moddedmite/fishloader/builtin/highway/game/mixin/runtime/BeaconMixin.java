package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.Block;
import net.minecraft.ItemStack;
import net.minecraft.TileEntityBeacon;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntityBeacon.class)
abstract class BeaconMixin {
    // R196 compares this local ID against eight blocks. Leave the scan and level logic intact.
    @ModifyExpressionValue(method = "updateState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;getBlockId(III)I"))
    private int highway$base(int slot) {
        var allowed = MiteDataMaps.beaconBase(slot);
        return allowed == null ? slot : allowed ? Block.blockIron.blockID : 0;
    }

    @ModifyReturnValue(method = "isItemValidForSlot", at = @At("RETURN"))
    private boolean highway$payment(boolean original, int slot, ItemStack stack) {
        return MiteDataMaps.beaconPayment(stack, original);
    }
}

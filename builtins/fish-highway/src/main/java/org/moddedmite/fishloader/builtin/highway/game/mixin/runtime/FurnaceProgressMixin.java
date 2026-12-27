package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Container;
import net.minecraft.ContainerFurnace;
import net.minecraft.ICrafting;
import net.minecraft.TileEntityFurnace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ContainerFurnace.class)
public abstract class FurnaceProgressMixin {
    @Shadow private TileEntityFurnace furnace;

    // Packet105 carries signed shorts. The low word replaces the previous value,
    // so crossing back below 32768 also clears the high word.
    @Redirect(method = {"addCraftingToCrafters", "detectAndSendChanges"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ICrafting;sendProgressBarUpdate(Lnet/minecraft/Container;II)V"))
    private void highway$send(ICrafting listener, Container menu, int field, int value) {
        if ((field == 1 || field == 2) && value > Short.MAX_VALUE) {
            listener.sendProgressBarUpdate(menu, field, value & 65535);
            listener.sendProgressBarUpdate(menu, 16000 + field, value >>> 16);
        } else listener.sendProgressBarUpdate(menu, field, value);
    }

    @Inject(method = "updateProgressBar", at = @At("HEAD"), cancellable = true)
    private void highway$receive(int field, int high, CallbackInfo ci) {
        if (field == 16001) furnace.furnaceBurnTime = (high << 16) | (furnace.furnaceBurnTime & 65535);
        else if (field == 16002) furnace.currentItemBurnTime = (high << 16) | (furnace.currentItemBurnTime & 65535);
        else return;
        ci.cancel();
    }
}

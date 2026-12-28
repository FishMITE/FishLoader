package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import org.moddedmite.fishloader.builtin.highway.game.menu.AnvilWork;

@Mixin(targets="net.minecraft.ContainerRepairINNER2")
public abstract class AnvilTake {
    @Shadow @Final ContainerRepair repairContainer;
    @Inject(method="onPickupFromSlot",at=@At(value="INVOKE",
            target="Lnet/minecraft/ContainerRepair;getRepairInputInventory(Lnet/minecraft/ContainerRepair;)Lnet/minecraft/IInventory;",ordinal=0),cancellable=true)
    private void fish$take(EntityPlayer player,ItemStack stack,CallbackInfo ci) {
        var work = (AnvilWork)repairContainer;
        if (work.fish$finish(player)) {
            work.fish$done();
            ci.cancel();
        }
    }

    @Inject(method="onPickupFromSlot",at=@At("RETURN"))
    private void fish$post(EntityPlayer player,ItemStack stack,CallbackInfo ci) {
        ((AnvilWork)repairContainer).fish$done();
    }
    @ModifyArg(method="onPickupFromSlot",at=@At(value="INVOKE",
            target="Lnet/minecraft/TileEntityAnvil;addDamage(Lnet/minecraft/World;IIII)V"),index=4)
    private int fish$damage(int value) { return ((AnvilWork)repairContainer).fish$damage(value); }
}

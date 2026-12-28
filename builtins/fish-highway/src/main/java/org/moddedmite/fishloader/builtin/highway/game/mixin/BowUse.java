package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Item.class)
public abstract class BowUse {
    @Unique
    private boolean highway$isBow(ItemStack stack) {
        return stack != null && stack.getItem() == (Object)this
                && ((IItemExtension)this).canPerformAction(stack, ItemAbilities.BOW_SHOOT);
    }

    @Inject(method="getMaxItemUseDuration", at=@At("HEAD"), cancellable=true)
    private void highway$duration(ItemStack stack, CallbackInfoReturnable<Integer> result) {
        if (highway$isBow(stack)) result.setReturnValue(Item.bow.getMaxItemUseDuration(stack));
    }

    @Inject(method="getItemInUseAction", at=@At("HEAD"), cancellable=true)
    private void highway$action(ItemStack stack, EntityPlayer player, CallbackInfoReturnable<EnumItemInUseAction> result) {
        if (highway$isBow(stack)) result.setReturnValue(EnumItemInUseAction.BOW);
    }

    @Inject(method="onItemRightClick", at=@At("HEAD"), cancellable=true)
    private void highway$draw(EntityPlayer player, float partial, boolean ctrl, CallbackInfoReturnable<Boolean> result) {
        if (highway$isBow(player.getHeldItemStack()))
            result.setReturnValue(((IItemExtension)this).useBow(player, partial, ctrl));
    }

    @Inject(method="onPlayerStoppedUsing", at=@At("HEAD"), cancellable=true)
    private void highway$release(ItemStack stack, World world, EntityPlayer player, int remaining, CallbackInfo ci) {
        if (!highway$isBow(stack)) return;
        ((IItemExtension)this).releaseBow(stack, world, player, remaining);
        ci.cancel();
    }
}

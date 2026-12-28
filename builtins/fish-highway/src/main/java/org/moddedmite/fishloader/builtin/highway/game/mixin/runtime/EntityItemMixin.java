package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.EntityItem;
import net.minecraft.core.component.MutableDataComponentHolder;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(EntityItem.class)
public abstract class EntityItemMixin {
    // R196 compares dropped stacks directly instead of using ItemStack.areItemStacksEqual.
    @Inject(method = "combineItems", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/ItemStack;getItem()Lnet/minecraft/Item;"), cancellable = true, require = 1)
    private void highway$compareComponents(EntityItem other, CallbackInfoReturnable<Boolean> result) {
        var left = (MutableDataComponentHolder) (Object) ((EntityItem) (Object) this).getEntityItem();
        var right = (MutableDataComponentHolder) (Object) other.getEntityItem();
        if (!left.getComponentsPatch().equals(right.getComponentsPatch())) result.setReturnValue(false);
    }

    @ModifyConstant(method = {"isImmuneToExplosion", "handleExplosion"},
            constant = @Constant(intValue = 256), require = 2, allow = 2)
    private int highway$blockLimit(int original) {
        return net.minecraft.Block.blocksList.length;
    }

    @ModifyExpressionValue(method = "isImmuneToExplosion", allow = 1,
            at = @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I"))
    private int highway$checkBlock(int itemSlot) {
        return BlockItemSlots.forComparison(itemSlot);
    }

    @ModifyExpressionValue(method = "handleExplosion", require = 2, allow = 2,
            slice = @Slice(to = @At(value = "INVOKE", target = "Lnet/minecraft/Block;getBlock(I)Lnet/minecraft/Block;")),
            at = @At(value = "FIELD", target = "Lnet/minecraft/Item;itemID:I"))
    private int highway$explosionBlock(int itemSlot) {
        return BlockItemSlots.forComparison(itemSlot);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.EntityItem;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemSlots;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(EntityItem.class)
public abstract class EntityItemMixin {
    @ModifyConstant(method = {"isImmuneToExplosion", "handleExplosion"},
            constant = @Constant(intValue = 256), require = 2, allow = 2)
    private int highway$blockLimit(int original) {
        return RuntimeSlots.BLOCK_COUNT;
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

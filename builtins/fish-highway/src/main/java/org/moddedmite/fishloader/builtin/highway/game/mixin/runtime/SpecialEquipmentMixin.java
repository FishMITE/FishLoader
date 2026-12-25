package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.RenderSnowMan;
import net.minecraft.RenderWitch;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemSlots;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin({RenderSnowMan.class, RenderWitch.class})
public abstract class SpecialEquipmentMixin {
    @ModifyConstant(method = {"renderSnowmanPumpkin", "func_82411_a"}, constant = @Constant(intValue = 256),
            require = 1, allow = 1)
    private int highway$blockLimit(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }

    // Snowmen test Item.itemID, witches test ItemStack.itemID. Both index with the stack.
    @ModifyExpressionValue(method = {"renderSnowmanPumpkin", "func_82411_a"}, require = 2, allow = 2,
            slice = @Slice(to = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/RenderBlocks;renderItemIn3d(I)Z")),
            at = {@At(value = "FIELD", target = "Lnet/minecraft/Item;itemID:I", ordinal = 0),
                    @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I")})
    private int highway$blockSlot(int itemSlot) {
        return BlockItemSlots.forComparison(itemSlot);
    }
}

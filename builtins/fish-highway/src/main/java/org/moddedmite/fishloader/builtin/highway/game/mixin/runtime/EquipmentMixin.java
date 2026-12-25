package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.RenderBiped;
import net.minecraft.RenderPlayer;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemSlots;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin({RenderBiped.class, RenderPlayer.class})
public abstract class EquipmentMixin {
    @ModifyConstant(method = {"func_130005_c", "renderSpecials"}, constant = @Constant(intValue = 256),
            require = 2, allow = 2)
    private int highway$blockLimit(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }

    // Only the first Item.itemID is the helmet test. The other two compare skull items.
    @ModifyExpressionValue(method = {"func_130005_c", "renderSpecials"}, require = 4, allow = 4,
            slice = @Slice(to = @At(value = "INVOKE", ordinal = 1,
                    target = "Lnet/minecraft/RenderBlocks;renderItemIn3d(I)Z")),
            at = {@At(value = "FIELD", target = "Lnet/minecraft/Item;itemID:I", ordinal = 0),
                    @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I")})
    private int highway$blockSlot(int itemSlot) {
        return BlockItemSlots.forComparison(itemSlot);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.ItemRenderer;
import net.minecraft.RenderItem;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ItemRenderer.class, RenderItem.class})
public abstract class ItemFormRenderMixin {
    // Both renderers first check the block array length, then read the form three times.
    // Later itemID reads still need the original item slot.
    @ModifyExpressionValue(method = {"renderItem", "doRenderItem"}, require = 4, allow = 4,
            at = {
                    @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I", ordinal = 0),
                    @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I", ordinal = 1),
                    @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I", ordinal = 2),
                    @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I", ordinal = 3)
            })
    private int highway$formSlot(int slot) {
        return BlockItemSlots.forComparison(slot);
    }
}

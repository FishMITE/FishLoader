package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.RenderItem;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemSlots;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderItem.class)
public abstract class RenderItemMixin {
    // This one texture check indexes blocksList without the length check used by doRenderItem.
    @ModifyExpressionValue(method = "renderDroppedItem", allow = 1, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ItemStack;itemID:I"))
    private int highway$blockTextureSlot(int slot) {
        int block = BlockItemSlots.forComparison(slot);
        return block < RuntimeSlots.BLOCK_COUNT ? block : 0;
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.RenderItem;
import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RenderItem.class)
public abstract class RenderItemMixin {
    // The same local also indexes Item.itemsList. Translate only the two block lookups.
    @Redirect(method = "renderItemIntoGUI", require = 2, allow = 2, at = @At(value = "FIELD",
            target = "Lnet/minecraft/Block;blocksList:[Lnet/minecraft/Block;", args = "array=get"))
    private Block highway$guiBlock(Block[] blocks, int slot) {
        int block = BlockItemSlots.forComparison(slot);
        return blocks[block < blocks.length ? block : slot];
    }

    // This one texture check indexes blocksList without the length check used by doRenderItem.
    @ModifyExpressionValue(method = "renderDroppedItem", allow = 1, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ItemStack;itemID:I"))
    private int highway$blockTextureSlot(int slot) {
        int block = BlockItemSlots.forComparison(slot);
        return block < net.minecraft.Block.blocksList.length ? block : 0;
    }
}

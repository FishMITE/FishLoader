package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Block;
import net.minecraft.ItemStack;
import net.minecraft.RenderItem;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RenderItem.class)
public abstract class RenderItemMixin {
    @ModifyVariable(method = "doRenderItem", at = @At("STORE"), index = 11)
    private float highway$bob(float offset, @Local(index = 10) ItemStack stack) {
        return IClientItemExtensions.of(stack).shouldBobAsEntity(stack) ? offset : 0;
    }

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

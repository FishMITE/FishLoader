package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.InventoryPlayer;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.RaycastCollision;
import net.minecraft.WorldClient;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class PickStateMixin {
    @Shadow public RaycastCollision objectMouseOver;
    @Shadow public WorldClient theWorld;

    @Redirect(method = "clickMiddleMouseButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/InventoryPlayer;setCurrentItem(IIZZ)V"))
    private void highway$pick(InventoryPlayer inventory, int id, int subtype, boolean variants, boolean creative) {
        var hit = objectMouseOver;
        if (hit.isBlock() && Item.itemsList[id] instanceof ItemBlock form
                && !BlockItemState.properties(form.getBlock()).isEmpty()) {
            var pos = new BlockPos(hit.block_hit_x, hit.block_hit_y, hit.block_hit_z);
            var state = ((WorldBlockStateAccess) (Object) theWorld).getBlockState(pos);
            if (state.getBlock() == form.getBlock()) {
                var picked = BlockItemState.capture(new ItemStack(form, 1, subtype), state);
                int empty = -1;
                for (int i = 0; i < 9; i++) {
                    var candidate = inventory.getStackInSlot(i);
                    if (candidate == null) {
                        if (empty < 0) empty = i;
                    } else if (candidate.itemID == id && (!variants || candidate.getItemSubtype() == subtype)
                            && ItemStack.areItemStackTagsEqual(candidate, picked)) {
                        inventory.currentItem = i;
                        return;
                    }
                }
                if (creative) {
                    if (empty >= 0) inventory.currentItem = empty;
                    inventory.setInventorySlotContents(inventory.currentItem, picked);
                }
                return;
            }
        }
        inventory.setCurrentItem(id, subtype, variants, creative);
    }
}

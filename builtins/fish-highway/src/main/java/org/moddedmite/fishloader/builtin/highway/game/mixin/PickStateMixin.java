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
import net.minecraft.EntityClientPlayerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class PickStateMixin {
    @Shadow public RaycastCollision objectMouseOver;
    @Shadow public WorldClient theWorld;
    @Shadow public EntityClientPlayerMP thePlayer;

    @Redirect(method = "clickMiddleMouseButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/InventoryPlayer;setCurrentItem(IIZZ)V"))
    private void highway$pick(InventoryPlayer inventory, int id, int subtype, boolean variants, boolean creative) {
        var hit = objectMouseOver;
        if (hit.isBlock() && Item.itemsList[id] instanceof ItemBlock form) {
            var pos = new BlockPos(hit.block_hit_x, hit.block_hit_y, hit.block_hit_z);
            var state = ((WorldBlockStateAccess) (Object) theWorld).getBlockState(pos);
            if (state.getBlock() == form.getBlock()) {
                var picked = state.getCloneItemStack(pos, theWorld, false, thePlayer);
                if (picked == null || picked.stackSize <= 0) return;
                if (picked.itemID == id && picked.getItemSubtype() == subtype && !picked.hasTagCompound()
                        && ItemStack.areItemStackTagsEqual(picked, new ItemStack(form, 1, subtype))) {
                    inventory.setCurrentItem(id, subtype, variants, creative);
                    return;
                }
                int empty = -1;
                for (int i = 0; i < 9; i++) {
                    var candidate = inventory.getStackInSlot(i);
                    if (candidate == null) {
                        if (empty < 0) empty = i;
                    } else if (candidate.itemID == picked.itemID && candidate.getItemSubtype() == picked.getItemSubtype()
                            && ItemStack.areItemStackTagsEqual(candidate, picked)) {
                        inventory.currentItem = i;
                        return;
                    }
                }
                if (creative) {
                    if (empty >= 0) inventory.currentItem = empty;
                    var current = inventory.getCurrentItemStack();
                    if (current != null && ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)current)
                            .isNotReplaceableByPickAction(thePlayer)) return;
                    inventory.setInventorySlotContents(inventory.currentItem, picked);
                }
                return;
            }
        }
        inventory.setCurrentItem(id, subtype, variants, creative);
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "clickMiddleMouseButton", at = @At("HEAD"), cancellable = true)
    private void highway$pickData(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var hit = objectMouseOver;
        if (hit == null || !hit.isBlock() || !thePlayer.inCreativeMode() || !net.minecraft.GuiScreen.isCtrlKeyDown()) return;
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                new org.moddedmite.fishloader.builtin.highway.game.network.ComponentPick(
                        hit.block_hit_x, hit.block_hit_y, hit.block_hit_z));
        ci.cancel();
    }
}

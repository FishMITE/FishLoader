package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.client.model.ItemMeshes;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import com.llamalad7.mixinextras.sugar.*;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.lwjgl.opengl.GL11;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.moddedmite.fishloader.builtin.highway.game.resources.ModelBindings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemRenderer.class)
abstract class BowLayers {
    // Both hand views share this draw. Leave the subsequent enchantment passes untouched.
    @WrapOperation(method="renderItem", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/ItemRenderer;renderItemIn2D(Lnet/minecraft/Tessellator;FFFFIIF)V"))
    private void highway$draw(Tessellator tess, float u1, float v0, float u0, float v1, int w, int h,
                              float depth, Operation<Void> original, EntityLivingBase holder, ItemStack stack, int pass) {
        var layers = ClientModels.layers(stack.getItem());
        if (layers.size() > 1) {
            if (pass != 0) return;
            GL11.glPushAttrib(GL11.GL_CURRENT_BIT);
            try {
                for (int i = 0; i < layers.size(); i++) {
                    var icon = layers.get(i);
                    int color = stack.getItem().getColorFromItemStack(stack, i);
                    GL11.glColor3f(((color >> 16) & 255)/255f, ((color >> 8) & 255)/255f, (color & 255)/255f);
                    original.call(tess, icon.getMaxU(), icon.getMinV(), icon.getMinU(), icon.getMaxV(),
                            icon.getIconWidth(), icon.getIconHeight(), depth);
                }
            } finally {
                GL11.glPopAttrib();
            }
            return;
        }
        if (pass != 0 || !(holder instanceof EntityPlayer player) || player.getItemInUse() == null
                || player.getItemInUse().getItem() != stack.getItem() || !ModelBindings.layeredBow(stack.getItem())) {
            original.call(tess, u1, v0, u0, v1, w, h, depth);
            return;
        }
        int stage = ClientModels.bowStage(ItemBow.getFractionPulled(stack, player.getItemInUseCount()));
        Icon bow = ClientModels.bowFrame(stack.getItem(), stage);
        if (bow == null) {
            original.call(tess, u1, v0, u0, v1, w, h, depth);
            return;
        }
        original.call(tess, bow.getMaxU(), bow.getMinV(), bow.getMinU(), bow.getMaxV(),
                bow.getIconWidth(), bow.getIconHeight(), depth);
        if (player.nocked_arrow == null) return;
        Icon arrow = player.nocked_arrow.getIconFromSubtype(0);
        if (arrow == null) return;
        // The held quad mirrors U. Move the arrow back one logical pixel per stage.
        float offset = (2 - stage) / 16F;
        float epsilon = 1F / 1024;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(-offset, offset, epsilon);
            original.call(tess, arrow.getMaxU(), arrow.getMinV(), arrow.getMinU(), arrow.getMaxV(),
                    arrow.getIconWidth(), arrow.getIconHeight(), depth + 2 * epsilon);
        } finally {
            GL11.glPopMatrix();
        }
    }

    @org.spongepowered.asm.mixin.Shadow private ItemStack itemToRender;
    @org.spongepowered.asm.mixin.Shadow private int equippedItemSlot;

    @org.spongepowered.asm.mixin.injection.Inject(method="updateEquippedItem",
            at=@At(value="CONSTANT", args="floatValue=0.4"))
    private void highway$reequip(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci,
            @com.llamalad7.mixinextras.sugar.Local(index=1) EntityClientPlayerMP player,
            @com.llamalad7.mixinextras.sugar.Local(index=2) ItemStack next,
            @com.llamalad7.mixinextras.sugar.Local(index=3) com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef same,
            @com.llamalad7.mixinextras.sugar.Share("before") com.llamalad7.mixinextras.sugar.ref.LocalRef<ItemStack> before) {
        var old = before.get();
        if (old == null || next == null || old == next) return;
        boolean animate = ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)old)
                .shouldCauseReequipAnimation(next, equippedItemSlot != player.inventory.currentItem);
        same.set(!animate);
        itemToRender = animate ? old : next;
        if (!animate) equippedItemSlot = player.inventory.currentItem;
    }

    @org.spongepowered.asm.mixin.injection.Inject(method="updateEquippedItem", at=@At("HEAD"))
    private void highway$before(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci,
            @com.llamalad7.mixinextras.sugar.Share("before") com.llamalad7.mixinextras.sugar.ref.LocalRef<ItemStack> before) {
        before.set(itemToRender);
    }

    // Keep native map handling, lighting and glint. Discard only the native pose for custom hands.
    @Inject(method = "renderItemInFirstPerson", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/EntityClientPlayerMP;getItemInUseCount()I"))
    private void highway$hand(float tick, CallbackInfo ci, @Local(index = 9) ItemStack stack,
            @Local(index = 4) EntityClientPlayerMP player, @Local(index = 3) float equip,
            @Share("custom") LocalBooleanRef custom) {
        if (IClientItemExtensions.of(stack).applyCustomHandTransform(player, stack, tick, equip, player.getSwingProgress(tick))) {
            GL11.glPushMatrix();
            custom.set(true);
        }
    }

    @Inject(method = "renderItemInFirstPerson", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Item;requiresMultipleRenderPasses()Z"))
    private void highway$restore(float tick, CallbackInfo ci, @Share("custom") LocalBooleanRef custom) {
        if (custom.get()) GL11.glPopMatrix();
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="renderItemInFirstPerson")
    private void highway$firstPerson(float tick, Operation<Void> original) {
        ScopedValue.where(ItemMeshes.FIRST_PERSON,true).run(() -> original.call(tick));
    }

    @Inject(method="renderItem",at=@At("HEAD"),cancellable=true)
    private void highway$mesh(EntityLivingBase holder,ItemStack stack,int pass,CallbackInfo ci) {
        if (ItemMeshes.held(holder,stack,pass)) ci.cancel();
    }
}

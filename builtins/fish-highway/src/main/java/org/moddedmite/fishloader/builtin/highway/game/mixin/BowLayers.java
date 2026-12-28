package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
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
}

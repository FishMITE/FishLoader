package org.moddedmite.fishloader.builtin.highway.game.client.renderer;

import net.minecraft.*;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.lwjgl.opengl.GL11;

public final class ArmorRendering {
    public static ModelBase prepare(ModelBiped original, ItemStack stack, EntityLivingBase entity, int slot, float tick) {
        var extension = IClientItemExtensions.of(stack);
        var model = extension.getGenericArmorModel(stack, slot, original);
        if (model instanceof ModelBiped biped && model != original) {
            biped.heldItemLeft = original.heldItemLeft;
            biped.heldItemRight = original.heldItemRight;
            biped.isSneak = original.isSneak;
            biped.aimedBow = original.aimedBow;
            biped.bipedHead.showModel = original.bipedHead.showModel;
            biped.bipedHeadwear.showModel = original.bipedHeadwear.showModel;
            biped.bipedBody.showModel = original.bipedBody.showModel;
            biped.bipedLeftArm.showModel = original.bipedLeftArm.showModel;
            biped.bipedRightArm.showModel = original.bipedRightArm.showModel;
            biped.bipedLeftLeg.showModel = original.bipedLeftLeg.showModel;
            biped.bipedRightLeg.showModel = original.bipedRightLeg.showModel;
        }
        extension.setupModelAnimations(entity, stack, slot, model, tick);
        return model;
    }

    public static void tint(ItemStack stack, int slot, int layer, float red, float green, float blue) {
        int fallback = Math.round(red*255)<<16 | Math.round(green*255)<<8 | Math.round(blue*255);
        int color = IClientItemExtensions.of(stack).getArmorLayerTintColor(stack, slot, layer, fallback);
        GL11.glColor3f(((color>>16)&255)/255f, ((color>>8)&255)/255f, (color&255)/255f);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.client.extensions.common.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import org.lwjgl.opengl.GL11;

@Mixin(GuiIngame.class)
abstract class EquipmentOverlay {
    @Inject(method = "renderGameOverlay", at = @At("TAIL"))
    private void highway$equipment(float tick, boolean screen, int x, int y, CallbackInfo ci) {
        var mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        highway$effects(mc, (GuiIngame)(Object)this);
        if (mc.gameSettings.thirdPersonView != 0) return;
        for (int slot = 0; slot < 4; slot++) {
            var stack = mc.thePlayer.inventory.armorItemInSlot(slot);
            if (stack != null) IClientItemExtensions.of(stack).renderFirstPersonOverlay(
                    stack, slot, mc.thePlayer, (GuiIngame)(Object)this, tick);
        }
    }

    @Unique private static final ResourceLocation highway$inventory = new ResourceLocation("textures/gui/container/inventory.png", false);

    @Unique private static void highway$effects(Minecraft mc, GuiIngame gui) {
        int right = 0, x = 0, y = 2;
        for (Object value : mc.thePlayer.getActivePotionEffects()) {
            var effect = (net.minecraft.world.effect.MobEffectInstance)value;
            if (!effect.showIcon()) continue;
            var ext = IClientMobEffectExtensions.of(effect);
            if (!ext.isVisibleInGui(effect)) continue;
            if (right == 0) {
                right = new ScaledResolution(mc.gameSettings, mc.displayWidth, mc.displayHeight).getScaledWidth() - 20;
                x = right;
            } else if (x < 2) {
                y += 20;
                x = right;
            }
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            GL11.glPushMatrix();
            try {
                GL11.glColor4f(1, 1, 1, 1);
                var potion = Potion.potionTypes[effect.getPotionID()];
                if (!ext.extractHudIcon(effect, gui, x, y, 18, 18, -1) && potion.hasStatusIcon()) {
                    mc.getTextureManager().bindTexture(highway$inventory);
                    int index = potion.getStatusIconIndex();
                    gui.drawTexturedModalRect(x, y, index % 8 * 18, 198 + index / 8 * 18, 18, 18);
                }
            } finally {
                GL11.glPopMatrix();
                GL11.glPopAttrib();
            }
            x -= 20;
        }
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.Container;
import net.minecraft.GuiContainer;
import net.minecraft.GuiContainerCreative;
import net.minecraft.InventoryEffectRenderer;
import org.lwjgl.opengl.GL11;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.CreativeTabStrip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(InventoryEffectRenderer.class)
public abstract class CreativeEffectsMixin extends GuiContainer {
    protected CreativeEffectsMixin(Container container) { super(container); }

    @Unique private int highway$effectWidth() {
        return Math.clamp(guiLeft - CreativeTabStrip.WIDTH, 1, 128);
    }

    // Keep MITE's status boxes and their tooltip hit regions together.
    @ModifyConstant(method = {"displayDebuffEffects", "drawMalnourishedBoxTooltip",
            "drawInsulinResistantBoxTooltip", "drawCurseBoxTooltip"},
            constant = @Constant(intValue = 128), require = 4, allow = 4)
    private int highway$leaveTabSpace(int offset) {
        return (Object) this instanceof GuiContainerCreative ? highway$effectWidth() + CreativeTabStrip.WIDTH : offset;
    }

    @ModifyConstant(method = {"drawMalnourishedBoxTooltip", "drawInsulinResistantBoxTooltip", "drawCurseBoxTooltip"},
            constant = @Constant(intValue = 123), require = 3, allow = 3)
    private int highway$effectHitWidth(int width) {
        return (Object) this instanceof GuiContainerCreative ? width * highway$effectWidth() / 128 : width;
    }

    // At the minimum GUI width, fit the boxes against the left edge without moving the inventory.
    @WrapOperation(method = "drawScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/InventoryEffectRenderer;displayDebuffEffects()V"))
    private void highway$fitEffects(InventoryEffectRenderer screen, Operation<Void> draw) {
        if (!(screen instanceof GuiContainerCreative) || highway$effectWidth() == 128) {
            draw.call(screen);
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glScalef(highway$effectWidth() / 128f, 1, 1);
            draw.call(screen);
        } finally {
            GL11.glPopMatrix();
        }
    }
}

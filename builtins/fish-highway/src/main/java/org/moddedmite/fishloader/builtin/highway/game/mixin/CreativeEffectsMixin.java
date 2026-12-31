package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import net.minecraft.Container;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.FontRenderer;
import net.minecraft.GuiContainer;
import net.minecraft.GuiContainerCreative;
import net.minecraft.InventoryEffectRenderer;
import net.minecraft.PotionEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.CreativeTabStrip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryEffectRenderer.class)
public abstract class CreativeEffectsMixin extends GuiContainer {
    protected CreativeEffectsMixin(Container container) { super(container); }

    @Unique private boolean highway$customLabel;
    @Unique private ScreenEvent.RenderInventoryMobEffects highway$layout;
    @Unique private Collection<MobEffectInstance> highway$effects;

    @WrapMethod(method = "drawScreen")
    private void highway$frame(int x, int y, float tick, Operation<Void> draw) {
        var layout = highway$layout;
        var effects = highway$effects;
        boolean label = highway$customLabel;
        highway$customLabel = false;
        highway$layout = null;
        highway$effects = null;
        try {
            draw.call(x, y, tick);
        } finally {
            highway$layout = layout;
            highway$effects = effects;
            highway$customLabel = label;
        }
    }

    @WrapOperation(method = "initGui", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityClientPlayerMP;getActivePotionEffects()Ljava/util/Collection;"))
    private Collection<MobEffectInstance> highway$initialEffects(EntityClientPlayerMP player, Operation<Collection<MobEffectInstance>> get) {
        return get.call(player).stream()
                .filter(effect -> IClientMobEffectExtensions.of(effect).isVisibleInInventory(effect)).toList();
    }

    // R196 queries once for spacing and again to draw. Both need the same filtered snapshot.
    @WrapOperation(method = "displayDebuffEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityClientPlayerMP;getActivePotionEffects()Ljava/util/Collection;"), require = 2)
    private Collection<MobEffectInstance> highway$visible(EntityClientPlayerMP player, Operation<Collection<MobEffectInstance>> get) {
        if (highway$effects == null) {
            highway$effects = get.call(player).stream()
                    .filter(effect -> IClientMobEffectExtensions.of(effect).isVisibleInInventory(effect)).toList();
        }
        return highway$effects;
    }

    @ModifyConstant(method = "displayDebuffEffects", constant = @Constant(intValue = 140), require = 4)
    private int highway$backgroundWidth(int width) {
        return highway$layout.isCompact() ? 32 : width;
    }

    @WrapOperation(method = "displayDebuffEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/FontRenderer;drawStringWithShadow(Ljava/lang/String;III)I"))
    private int highway$effectLabel(FontRenderer font, String text, int x, int y, int color, Operation<Integer> draw) {
        return highway$customLabel || highway$layout.isCompact() ? 0 : draw.call(font, text, x, y, color);
    }

    @Unique private int highway$effectWidth() {
        return highway$layout.isCompact() ? Math.clamp(highway$layout.getAvailableSpace(), 1, 32)
                : (Object)this instanceof GuiContainerCreative ? Math.clamp(highway$layout.getAvailableSpace(), 1, 128) : 128;
    }

    @Inject(method = {"drawMalnourishedBoxTooltip", "drawInsulinResistantBoxTooltip", "drawCurseBoxTooltip"},
            at = @At("HEAD"), cancellable = true)
    private void highway$hideTooltip(int x, int y, CallbackInfo ci) {
        if (highway$layout != null && highway$layout.isCanceled()) ci.cancel();
    }

    // Keep MITE's status boxes and their tooltip hit regions together.
    @ModifyConstant(method = {"displayDebuffEffects", "drawMalnourishedBoxTooltip",
            "drawInsulinResistantBoxTooltip", "drawCurseBoxTooltip"},
            constant = @Constant(intValue = 128), require = 4, allow = 4)
    private int highway$leaveTabSpace(int offset) {
        return highway$layout == null ? offset : guiLeft - highway$layout.getHorizontalOffset();
    }

    @ModifyConstant(method = {"drawMalnourishedBoxTooltip", "drawInsulinResistantBoxTooltip", "drawCurseBoxTooltip"},
            constant = @Constant(intValue = 123), require = 3, allow = 3)
    private int highway$effectHitWidth(int width) {
        return highway$layout == null ? width : width * highway$effectWidth() / 128;
    }

    // At the minimum GUI width, fit the boxes against the left edge without moving the inventory.
    @WrapOperation(method = "drawScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/InventoryEffectRenderer;displayDebuffEffects()V"))
    private void highway$fitEffects(InventoryEffectRenderer screen, Operation<Void> draw) {
        int space = guiLeft - (screen instanceof GuiContainerCreative ? CreativeTabStrip.WIDTH : 0);
        int width = screen instanceof GuiContainerCreative ? Math.clamp(space, 1, 128) : 128;
        highway$layout = NeoForge.EVENT_BUS.post(new ScreenEvent.RenderInventoryMobEffects(
                screen, space, false, space - width));
        if (highway$layout.isCanceled()) return;
        int naturalWidth = highway$layout.isCompact() ? 32 : 128;
        if (highway$effectWidth() == naturalWidth) {
            draw.call(screen);
            return;
        }
        GL11.glPushMatrix();
        try {
            float scale = (float)highway$effectWidth() / naturalWidth;
            GL11.glTranslatef(highway$layout.getHorizontalOffset() * (1 - scale), 0, 0);
            GL11.glScalef(scale, 1, 1);
            draw.call(screen);
        } finally {
            GL11.glPopMatrix();
        }
    }

    @WrapOperation(method = "displayDebuffEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Potion;hasStatusIcon()Z"))
    private boolean highway$icon(net.minecraft.Potion potion, Operation<Boolean> original,
            @com.llamalad7.mixinextras.sugar.Local(index = 8) PotionEffect effect,
            @com.llamalad7.mixinextras.sugar.Local(index = 1) int x,
            @com.llamalad7.mixinextras.sugar.Local(index = 2) int y) {
        var instance = (MobEffectInstance)effect;
        var ext = IClientMobEffectExtensions.of(instance);
        highway$customLabel = !highway$layout.isCompact() && ext.extractInventoryText(instance, this, x + 28, y + 6, 100, -1);
        return instance.showIcon() && !ext.extractInventoryIcon(instance, this, x + 6, y + 7, 18, 18, -1) && original.call(potion);
    }
}

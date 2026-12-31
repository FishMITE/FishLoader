package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

public interface IClientMobEffectExtensions {
    static IClientMobEffectExtensions of(MobEffectInstance instance) { return of(instance.getEffect().value()); }
    static IClientMobEffectExtensions of(MobEffect value) { return RegisterClientExtensionsEvent.MOBEFFECTS.get(value); }

    default boolean isVisibleInInventory(MobEffectInstance instance) { return true; }

    default boolean extractInventoryIcon(MobEffectInstance effect, net.minecraft.GuiContainer screen,
            int x, int y, int width, int height, int color) { return false; }
    default boolean extractInventoryText(MobEffectInstance effect, net.minecraft.GuiContainer screen,
            int x, int y, int width, int color) { return false; }

    default boolean isVisibleInGui(MobEffectInstance instance) { return true; }
    default boolean extractHudIcon(MobEffectInstance instance, net.minecraft.GuiIngame gui, int x, int y,
            int width, int height, int color) { return false; }
}

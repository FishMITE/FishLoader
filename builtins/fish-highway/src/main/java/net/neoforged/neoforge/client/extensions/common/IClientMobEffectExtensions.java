package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.Potion;
import net.minecraft.PotionEffect;

public interface IClientMobEffectExtensions {
    static IClientMobEffectExtensions of(PotionEffect instance) { return of(Potion.potionTypes[instance.getPotionID()]); }
    static IClientMobEffectExtensions of(Potion value) { return RegisterClientExtensionsEvent.MOBEFFECTS.get(value); }

    default boolean isVisibleInInventory(PotionEffect instance) { return true; }

    default boolean extractInventoryIcon(PotionEffect effect, net.minecraft.GuiContainer screen,
            int x, int y, int width, int height, int color) { return false; }
    default boolean extractInventoryText(PotionEffect effect, net.minecraft.GuiContainer screen,
            int x, int y, int width, int color) { return false; }

    /** Only effects with registered extensions participate in the R196 HUD strip. */
    default boolean isVisibleInGui(PotionEffect instance) { return true; }
    default boolean extractHudIcon(PotionEffect instance, net.minecraft.GuiIngame gui, int x, int y,
            int width, int height, int color) { return false; }
    static boolean isRegistered(PotionEffect instance) {
        return RegisterClientExtensionsEvent.MOBEFFECTS.contains(Potion.potionTypes[instance.getPotionID()]);
    }
}

package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.Potion;
import net.minecraft.PotionEffect;

public interface IClientMobEffectExtensions {
    static IClientMobEffectExtensions of(PotionEffect instance) { return of(Potion.potionTypes[instance.getPotionID()]); }
    static IClientMobEffectExtensions of(Potion value) { return RegisterClientExtensionsEvent.MOBEFFECTS.get(value); }

    default boolean isVisibleInInventory(PotionEffect instance) { return true; }
}

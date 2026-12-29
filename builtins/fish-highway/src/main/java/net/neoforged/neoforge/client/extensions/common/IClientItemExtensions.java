package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.FontRenderer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;

public interface IClientItemExtensions {
    static IClientItemExtensions of(ItemStack stack) { return of(stack.getItem()); }
    static IClientItemExtensions of(Item value) { return RegisterClientExtensionsEvent.ITEMS.get(value); }

    default boolean shouldBobAsEntity(ItemStack stack) { return true; }
    default Identifier getTooltipTexture(ItemStack stack) { return null; }
    default FontRenderer getTooltipFont(ItemStack stack, FontRenderer fallback) { return fallback; }
}

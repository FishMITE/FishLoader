package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.ItemStack;
import net.minecraft.Slot;

/** Creative search builds the lines itself and bypasses GuiContainer's item overload. */
public interface TooltipContext {
    void highway$withItem(ItemStack stack, Slot slot, Runnable draw);
}

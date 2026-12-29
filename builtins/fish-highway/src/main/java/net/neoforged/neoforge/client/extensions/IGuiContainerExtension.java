package net.neoforged.neoforge.client.extensions;

import net.minecraft.Container;
import net.minecraft.Slot;

/** Implemented by GuiContainer. Positions are in scaled screen pixels. */
public interface IGuiContainerExtension {
    int getGuiLeft();
    int getGuiTop();
    int getGuiWidth();
    int getGuiHeight();
    /** Current frame's hovered slot, available from Render.Foreground onward, or null. */
    Slot getHoveredSlot();
    Container getContainer();
}

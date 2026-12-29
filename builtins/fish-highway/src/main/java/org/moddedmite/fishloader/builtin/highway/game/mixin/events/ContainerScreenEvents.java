package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.Container;
import net.minecraft.GuiContainer;
import net.minecraft.Slot;
import net.neoforged.neoforge.client.extensions.IGuiContainerExtension;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiContainer.class)
public abstract class ContainerScreenEvents implements IGuiContainerExtension {
    @Shadow protected int guiLeft, guiTop, xSize, ySize;
    @Shadow public Container inventorySlots;
    @Shadow private Slot theSlot;

    @Override public int getGuiLeft() { return guiLeft; }
    @Override public int getGuiTop() { return guiTop; }
    @Override public int getGuiWidth() { return xSize; }
    @Override public int getGuiHeight() { return ySize; }
    @Override public Slot getHoveredSlot() { return theSlot; }
    @Override public Container getContainer() { return inventorySlots; }

    @Inject(method = "drawScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/GuiContainer;drawGuiContainerBackgroundLayer(FII)V", shift = At.Shift.AFTER))
    private void highway$containerBackground(int x, int y, float tick, CallbackInfo ci) {
        theSlot = null;
        ((ScreenHooks.Access)this).highway$screenHooks().background();
    }

    // The slot matrix has been popped here. Both events use screen coordinates, before the tooltip.
    @Inject(method = "drawScreen", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL11;glPopMatrix()V", shift = At.Shift.AFTER), allow = 1)
    private void highway$containerForeground(int x, int y, float tick, CallbackInfo ci) {
        ((ScreenHooks.Access)this).highway$screenHooks().foreground();
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(GuiContainer.class)
public abstract class WorkbenchTooltipMixin {
    @Shadow public Container inventorySlots;

    @Redirect(method = "drawItemStackTooltip(Lnet/minecraft/ItemStack;IILnet/minecraft/Slot;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/BlockWorkbench;getToolMaterial(I)Lnet/minecraft/Material;"))
    private Material highway$material(int meta) {
        var block = WorkbenchRules.custom(inventorySlots);
        return block == null ? BlockWorkbench.getToolMaterial(meta) : block.tier().material();
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(GuiCrafting.class)
public abstract class WorkbenchTitleMixin {
    @Redirect(method = "drawGuiContainerForegroundLayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Translator;get(Ljava/lang/String;)Ljava/lang/String;", ordinal = 0))
    private String highway$title(String key) {
        var block = WorkbenchRules.custom(((GuiCrafting)(Object)this).inventorySlots);
        return block == null ? Translator.get(key) : block.getLocalizedName();
    }
}

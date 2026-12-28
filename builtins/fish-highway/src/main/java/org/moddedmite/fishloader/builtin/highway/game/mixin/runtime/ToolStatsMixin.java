package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ItemTool;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ItemTool.class, priority = 1100)
abstract class ToolStatsMixin {
    @Inject(method = "getMaterialHarvestEfficiency", at = @At("HEAD"), cancellable = true)
    private void highway$efficiency(CallbackInfoReturnable<Float> ci) {
        var tool = MiteDataMaps.item(((ItemTool)(Object)this).itemID, MiteDataMaps.TOOL_MATERIAL);
        if (tool != null) tool.harvestEfficiency().ifPresent(ci::setReturnValue);
    }

    @Inject(method = "getMaterialHarvestLevel", at = @At("HEAD"), cancellable = true)
    private void highway$level(CallbackInfoReturnable<Integer> ci) {
        var tool = MiteDataMaps.item(((ItemTool)(Object)this).itemID, MiteDataMaps.TOOL_MATERIAL);
        if (tool != null) tool.harvestLevel().ifPresent(ci::setReturnValue);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ItemTool;
import net.minecraft.Material;
import net.neoforged.neoforge.common.extensions.IMaterialExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemTool.class)
public abstract class ToolMaterialMixin {
    @Shadow private Material effective_material;

    @Inject(method = "getMaterialHarvestEfficiency", at = @At("HEAD"), cancellable = true)
    private void highway$customMaterialEfficiency(CallbackInfoReturnable<Float> ci) {
        if (effective_material == null) return;
        float custom = ((IMaterialExtension) (Object) effective_material).getCustomHarvestEfficiency();
        if (!Float.isNaN(custom)) ci.setReturnValue(custom);
    }
}

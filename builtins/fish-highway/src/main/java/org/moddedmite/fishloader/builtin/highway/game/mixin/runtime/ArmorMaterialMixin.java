package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ItemArmor;
import net.minecraft.Material;
import net.neoforged.neoforge.common.extensions.IMaterialExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemArmor.class)
public abstract class ArmorMaterialMixin {
    @Shadow protected Material effective_material;
    @Shadow private boolean is_chain_mail;

    @Inject(method = "getMaterialProtection", at = @At("HEAD"), cancellable = true)
    private void highway$customMaterialProtection(CallbackInfoReturnable<Integer> ci) {
        if (effective_material == null) return;
        int custom = ((IMaterialExtension) (Object) effective_material).getCustomArmorProtection();
        if (custom >= 0) ci.setReturnValue(is_chain_mail ? Math.max(0, custom - 2) : custom);
    }
}

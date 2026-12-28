package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Enchantment;
import org.moddedmite.fishloader.builtin.highway.game.registry.LegacyEffectSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Enchantment.class)
public abstract class EnchantmentMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int highway$allocateLegacyEnchantmentSlot(int requested) {
        return LegacyEffectSlots.enchantment(requested);
    }
}

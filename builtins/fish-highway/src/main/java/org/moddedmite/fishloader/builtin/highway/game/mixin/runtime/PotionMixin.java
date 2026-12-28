package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Potion;
import org.moddedmite.fishloader.builtin.highway.game.registry.LegacyEffectSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Potion.class)
public abstract class PotionMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int highway$allocateLegacyPotionSlot(int requested) {
        return LegacyEffectSlots.potion(requested);
    }
}

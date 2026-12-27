package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayer.class)
public abstract class WorkbenchSpeedMixin {
    @Inject(method = "getBenchAndToolsModifier", at = @At("HEAD"), cancellable = true)
    private void highway$speed(Container menu, CallbackInfoReturnable<Float> result) {
        var block = WorkbenchRules.custom(menu);
        if (block != null) result.setReturnValue(block.tier().speedBonus());
    }
}

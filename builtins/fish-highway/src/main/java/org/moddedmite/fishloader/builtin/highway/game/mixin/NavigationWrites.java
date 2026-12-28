package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.PathNavigate;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.NavigationBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(PathNavigate.class)
abstract class NavigationWrites implements NavigationBridge {
    @Unique private long highway$writes;
    public long highway$revision() { return highway$writes; }

    @Inject(method = "setPath", at = @At("HEAD"))
    private void highway$path(CallbackInfoReturnable<Boolean> ci) { highway$writes++; }

    @Inject(method = {"clearPathEntity", "setSpeed"}, at = @At("HEAD"))
    private void highway$write(CallbackInfo ci) { highway$writes++; }
}

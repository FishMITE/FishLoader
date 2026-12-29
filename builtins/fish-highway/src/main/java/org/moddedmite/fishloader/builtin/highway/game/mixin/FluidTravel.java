package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({EntityFlying.class, EntitySquid.class})
abstract class FluidTravel {
    @Inject(method="moveEntityWithHeading",at=@At("HEAD"),cancellable=true)
    private void highway$travel(float strafe, float forward, CallbackInfo ci) {
        if (net.neoforged.neoforge.fluids.FluidContact.travel((EntityLivingBase)(Object)this,strafe,forward,.02f))
            ci.cancel();
    }
}

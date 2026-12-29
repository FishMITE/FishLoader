package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.client.extensions.common.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ModelBiped.class)
abstract class HeldPose {
    @Inject(method = "setRotationAngles", at = @At("TAIL"))
    private void highway$pose(float swing, float amount, float age, float yaw, float pitch, float scale,
                              Entity entity, CallbackInfo ci) {
        if (!(entity instanceof EntityLivingBase living)) return;
        var stack = living.getHeldItemStack();
        if (stack == null) return;
        var pose = IClientItemExtensions.of(stack).getArmPose(living, stack);
        if (pose != null) pose.apply((ModelBiped)(Object)this, living, stack, age);
    }
}

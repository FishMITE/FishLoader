package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import net.neoforged.neoforge.common.extensions.IEntityExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RendererLivingEntity.class)
abstract class RiderPose {
    @WrapOperation(method = "doRenderLiving", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/EntityLivingBase;isRiding()Z"))
    private boolean highway$sit(EntityLivingBase rider, Operation<Boolean> original) {
        return original.call(rider) && (rider.ridingEntity == null || ((IEntityExtension) rider.ridingEntity).shouldRiderSit());
    }
}

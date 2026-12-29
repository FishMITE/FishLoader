package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientPlayer.class})
abstract class FluidDescent {
    @Redirect(method="updateEntityActionState",at=@At(value="FIELD",target="Lnet/minecraft/MovementInput;jump:Z"))
    private boolean highway$descend(MovementInput input) {
        var player = (ClientPlayer)(Object)this;
        if (!input.sneak || player.capabilities.isFlying || player.ridingEntity != null
                || !player.isEntityAlive() || player.isSleeping()) return input.jump;
        var fluid = ((net.neoforged.neoforge.common.extensions.IEntityExtension)player)
                .getMaxHeightFluid(net.minecraft.tags.FluidTags.SWIMMABLE);
        if (fluid.isEmpty()) return input.jump;
        if (!input.jump) ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)player).goDownInLiquid(fluid);
        return false;
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(EntityLivingBase.class)
abstract class FluidBreathing {

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="onEntityUpdate",at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;isInsideOfMaterial(Lnet/minecraft/Material;)Z"))
    private boolean fish$drown(boolean water) {
        return water || net.neoforged.neoforge.fluids.FluidContact.enabled()
                && net.neoforged.neoforge.fluids.FluidContact.eye((Entity)(Object)this).settings.drowns();
    }
}

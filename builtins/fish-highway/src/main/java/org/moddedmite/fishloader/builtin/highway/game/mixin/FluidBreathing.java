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
    @Shadow protected abstract boolean isAIEnabled();

    @Inject(method="moveEntityWithHeading", cancellable=true, at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;isInWater()Z"))
    private void highway$travel(float strafe, float forward, CallbackInfo ci) {
        var entity = (EntityLivingBase)(Object)this;
        float acceleration = entity instanceof EntityEarthElemental ? .055f : isAIEnabled() ? .04f : .02f;
        if (net.neoforged.neoforge.fluids.FluidContact.travel(entity,strafe,forward,acceleration)) ci.cancel();
    }


    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="onEntityUpdate",at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;isInsideOfMaterial(Lnet/minecraft/Material;)Z"))
    private boolean fish$drown(boolean water) {
        return water || net.neoforged.neoforge.fluids.FluidContact.enabled()
                && net.neoforged.neoforge.fluids.FluidContact.eye((Entity)(Object)this).settings.drowns();
    }

    @Redirect(method="onEntityUpdate", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;canBreatheUnderwater()Z"))
    private boolean highway$breathe(EntityLivingBase living) {
        var fluid = net.neoforged.neoforge.fluids.FluidContact.enabled()
                ? net.neoforged.neoforge.fluids.FluidContact.eye(living) : Fluids.WATER;
        return ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)living)
                .canBreatheUnderFluid(fluid.isEmpty() ? Fluids.WATER : fluid);
    }

    @Redirect(method="moveEntityWithHeading", at=@At(value="FIELD", ordinal=0, target="Lnet/minecraft/Block;slipperiness:F"))
    private float highway$friction0(Block block, @com.llamalad7.mixinextras.sugar.Local(index=7) BlockInfo support) {
        return org.moddedmite.fishloader.builtin.highway.game.block.BlockHooks.friction((Entity)(Object)this, block, support);
    }

    @Redirect(method="moveEntityWithHeading", at=@At(value="FIELD", ordinal=1, target="Lnet/minecraft/Block;slipperiness:F"))
    private float highway$friction1(Block block, @com.llamalad7.mixinextras.sugar.Local(index=9) BlockInfo support) {
        return org.moddedmite.fishloader.builtin.highway.game.block.BlockHooks.friction((Entity)(Object)this, block, support);
    }

    @Inject(method="isOnLadder", at=@At("RETURN"), cancellable=true)
    private void highway$ladder(CallbackInfoReturnable<Boolean> result,
            @com.llamalad7.mixinextras.sugar.Local(index=1) int x,
            @com.llamalad7.mixinextras.sugar.Local(index=2) int y,
            @com.llamalad7.mixinextras.sugar.Local(index=3) int z) {
        var entity = (EntityLivingBase)(Object)this;
        var pos = new BlockPos(x,y,z);
        result.setReturnValue(((net.minecraft.world.level.WorldBlockStateAccess)entity.worldObj)
                .getBlockState(pos).isLadder(entity.worldObj, pos, entity));
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="onLivingUpdate",
            at=@At(value="INVOKE", target="Lnet/minecraft/EntityLivingBase;handleLavaMovement()Z"))
    private boolean highway$swim(boolean lava) {
        return lava || net.neoforged.neoforge.fluids.FluidContact.enabled()
                && ((net.neoforged.neoforge.common.extensions.IEntityExtension)this)
                .isInFluidMatching((entity, holder, depth) -> holder.value() instanceof FlowingFluid && holder.is(net.minecraft.tags.FluidTags.SWIMMABLE));
    }

    // R196 has already applied bow use, current, and collision modifiers to this acceleration.
    @Redirect(method="onLivingUpdate", slice=@Slice(from=@At(value="CONSTANT", args="doubleValue=0.04")),
            at=@At(value="FIELD", target="Lnet/minecraft/EntityLivingBase;motionY:D", opcode=181, ordinal=0))
    private void highway$jump(EntityLivingBase entity, double next) {
        ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)entity).jumpInLiquid(
                net.neoforged.neoforge.fluids.FluidContact.immersed(entity), 0, next - entity.motionY, 0);
    }

    @Unique private Fluid highway$submerged() {
        var fluid = net.neoforged.neoforge.fluids.FluidContact.eye((Entity)(Object)this);
        return fluid.isEmpty() ? Fluids.WATER : fluid;
    }

    @Redirect(method="onEntityUpdate", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/EntityLivingBase;extinguish()V"))
    private void highway$extinguish(EntityLivingBase rider) {
        if (((net.neoforged.neoforge.common.extensions.IEntityExtension)rider).canFluidExtinguish(highway$submerged()))
            rider.extinguish();
    }

    @Redirect(method="onEntityUpdate", at=@At(value="CONSTANT", ordinal=0, args="classValue=net.minecraft.EntityLivingBase"))
    private boolean highway$dismount(Object vehicle, Class<?> type) {
        var rider = (EntityLivingBase)(Object)this;
        return vehicle instanceof net.neoforged.neoforge.common.extensions.IEntityExtension mount
                && mount.dismountsUnderFluid(highway$submerged(), rider);
    }
}

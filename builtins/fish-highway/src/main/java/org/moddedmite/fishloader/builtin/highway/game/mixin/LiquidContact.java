package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class LiquidContact {

    @Inject(method="onEntityUpdate",at=@At("RETURN"))
    private void fish$contact(CallbackInfo ci) {
        net.neoforged.neoforge.fluids.FluidContact.apply((Entity)(Object)this);
    }

    @Redirect(method="playStepSound", at=@At(value="FIELD", target="Lnet/minecraft/Block;stepSound:Lnet/minecraft/StepSound;"))
    private StepSound highway$sound(Block block, int x, int y, int z, int id) {
        var entity = (Entity)(Object)this;
        if (block == Block.snow && id != block.blockID) y++;
        var state = org.moddedmite.fishloader.builtin.highway.game.Highway.getBlockState(entity.worldObj, x, y, z);
        return state.block() == block ? state.getSounds(entity.worldObj, new BlockPos(x,y,z), entity) : block.stepSound;
    }

    @Redirect(method="handleWaterMovement", at=@At(value="INVOKE", target="Lnet/minecraft/Entity;extinguish()V"))
    private void highway$quench(Entity entity) {
        if (((net.neoforged.neoforge.common.extensions.IEntityExtension)entity).canFluidExtinguish(Fluids.WATER))
            entity.extinguish();
    }
}

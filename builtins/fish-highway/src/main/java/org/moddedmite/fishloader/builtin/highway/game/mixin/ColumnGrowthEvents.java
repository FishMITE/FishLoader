package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.events.GrowthHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({BlockCactus.class, BlockReed.class})
public abstract class ColumnGrowthEvents {
    // Only change the growth roll. Keep the native environment and space checks.
    @ModifyExpressionValue(method="updateTick", at=@At(value="INVOKE", ordinal=1,
            target="Ljava/util/Random;nextFloat()F"))
    private float fish$grow(float roll, World world, int x, int y, int z) {
        return switch (GrowthHooks.roll(world,x,y,z)) {
            case GROW -> 1;
            case DO_NOT_GROW -> 0;
            case DEFAULT -> roll;
        };
    }

    @WrapOperation(method="updateTick", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;setBlockMetadataWithNotify(IIIII)Z"))
    private boolean fish$age(World world, int x, int y, int z, int metadata, int flags, Operation<Boolean> write) {
        var old = Highway.getBlockState(world,x,y,z);
        boolean changed = write.call(world,x,y,z,metadata,flags);
        if (changed && metadata != 0) GrowthHooks.grown(world,x,y,z,old);
        return changed;
    }

    @WrapOperation(method="updateTick", at=@At(value="INVOKE", target="Lnet/minecraft/World;setBlock(IIII)Z"))
    private boolean fish$growBlock(World world, int x, int y, int z, int id, Operation<Boolean> write) {
        var old = Highway.getBlockState(world,x,y,z);
        boolean changed = write.call(world,x,y,z,id);
        if (changed) GrowthHooks.grown(world,x,y,z,old);
        return changed;
    }
}

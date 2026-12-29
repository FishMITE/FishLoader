package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.events.GrowthHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockCrops.class)
public abstract class CropEvents {
    // Only change the growth roll. Keep the native environment and space checks.
    @ModifyExpressionValue(method="updateTick", at=@At(value="INVOKE", ordinal=4,
            target="Ljava/util/Random;nextInt(I)I"))
    private int fish$grow(int roll, World world, int x, int y, int z) {
        return switch (GrowthHooks.roll(world,x,y,z)) {
            case GROW -> 0;
            case DO_NOT_GROW -> 1;
            case DEFAULT -> roll;
        };
    }

    @WrapOperation(method="updateTick", at=@At(value="INVOKE", ordinal=3,
            target="Lnet/minecraft/World;setBlockMetadataWithNotify(IIIII)Z"))
    private boolean fish$age(World world, int x, int y, int z, int metadata, int flags, Operation<Boolean> write) {
        var old = Highway.getBlockState(world,x,y,z);
        boolean changed = write.call(world,x,y,z,metadata,flags);
        if (changed) GrowthHooks.grown(world,x,y,z,old);
        return changed;
    }

    @WrapOperation(method="getGrowthRate", at=@At(value="INVOKE", ordinal=9,
            target="Lnet/minecraft/World;getBlockId(III)I"))
    private int highway$neighbor(World world, int x, int y, int z, Operation<Integer> original) {
        int id = original.call(world, x, y, z);
        if (id == 0 || id == Block.tilledField.blockID) return id;
        var state = Highway.getBlockState(world, x, y, z);
        return state.isFertile(world, new net.minecraft.core.BlockPos(x,y,z)) ? Block.tilledField.blockID : id;
    }

    @WrapOperation(method="getGrowthRate", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/World;getBlockMetadata(III)I"))
    private int highway$fertility(World world, int x, int y, int z, Operation<Integer> original) {
        return Highway.getBlockState(world, x, y, z).isFertile(world, new net.minecraft.core.BlockPos(x,y,z)) ? 1 : 0;
    }
}

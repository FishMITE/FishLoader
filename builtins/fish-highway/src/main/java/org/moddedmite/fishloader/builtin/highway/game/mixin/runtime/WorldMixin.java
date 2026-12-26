package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.WideSection;
import net.minecraft.ExtendedBlockStorage;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin implements WorldBlockStateAccess {
    @Override public BlockState getBlockState(BlockPos pos) {
        World world = (World) (Object) this;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!world.isWithinBlockBounds(x, y, z)) return BlockState.AIR;
        var chunk = world.getChunkFromChunkCoords(x >> 4, z >> 4);
        if (chunk.isEmpty()) return BlockState.AIR;
        var section = chunk.getBlockStorageArray()[y >> 4];
        return section == null ? BlockState.AIR :
                ((WideSection) (Object) section).highway$state(x & 15, y & 15, z & 15);
    }

    @Override public boolean setBlock(BlockPos pos, BlockState state, int flags) {
        World world = (World) (Object) this;
        if (state == null) throw new NullPointerException("state");
        int id = state.isAir() ? 0 : state.getBlock().blockID;
        return StateWrite.apply(world, pos, state, () ->
                world.setBlock(pos.getX(), pos.getY(), pos.getZ(), id, state.getMetadata(), flags));
    }

    @Inject(method = "getBlockId", cancellable = true, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ExtendedBlockStorage;blockMSBArray:Lnet/minecraft/NibbleArray;", ordinal = 0))
    private void highway$readBlock(int x, int y, int z, CallbackInfoReturnable<Integer> result,
                                   @Local ExtendedBlockStorage section) {
        result.setReturnValue(section.getExtBlockID(x & 15, y & 15, z & 15));
    }
}

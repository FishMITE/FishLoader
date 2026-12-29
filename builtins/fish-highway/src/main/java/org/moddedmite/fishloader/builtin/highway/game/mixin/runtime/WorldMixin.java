package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.block.state.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import net.minecraft.ExtendedBlockStorage;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.neoforged.neoforge.capabilities.CapabilityListenerHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin implements WorldBlockStateAccess, CapabilityListenerHolder.Access, TimelineReload.Access {
    @org.spongepowered.asm.mixin.Unique private TimelineReload highway$timelines;

    public TimelineReload highway$timelines() {
        if (!((Object)this instanceof net.minecraft.WorldServer world)) throw new IllegalStateException("Server timelines only");
        if (highway$timelines == null) {
            highway$timelines = new TimelineReload(world);
            if (world.provider instanceof org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.Provider custom
                    && custom.dimensionType() != null) {
                highway$timelines.bindDimensionType(custom.dimensionType());
            }
        }
        return highway$timelines;
    }

    @org.spongepowered.asm.mixin.Unique private CapabilityListenerHolder highway$capabilities;

    @Override public CapabilityListenerHolder highway$listeners() {
        if (highway$capabilities == null) highway$capabilities = new CapabilityListenerHolder();
        return highway$capabilities;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void highway$cleanListeners(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (highway$capabilities != null) highway$capabilities.clean();
    }

    @Override public BlockState getBlockState(BlockPos pos) {
        World world = (World) (Object) this;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!world.isWithinBlockBounds(x, y, z)) return BlockState.AIR;
        var chunk = world.getChunkFromChunkCoords(x >> 4, z >> 4);
        if (chunk.isEmpty()) return BlockState.AIR;
        var section = chunk.getBlockStorageArray()[ExtendedChunk.index(chunk,y)];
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

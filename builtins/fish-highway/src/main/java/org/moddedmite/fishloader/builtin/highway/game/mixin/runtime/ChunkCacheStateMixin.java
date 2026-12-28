package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Chunk;
import net.minecraft.ChunkCache;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkCache.class)
public abstract class ChunkCacheStateMixin implements Highway.CachedStates {
    @Shadow private int chunkX;
    @Shadow private int chunkZ;
    @Shadow private Chunk[][] chunkArray;

    // Preserve R196 neighbor brightness. Let the extended chunk handle the sky above
    // the column and darkness below it instead of sampling the old boundary blocks.
    @ModifyConstant(method={"getSkyBlockTypeBrightness","getSpecialBlockBrightness","getLightValueExt"},
            constant=@Constant(expandZeroConditions=Constant.Condition.LESS_THAN_ZERO,ordinal=0),require=3,allow=3)
    private int highway$lightFloor(int original) {
        return ExtendedChunk.layout(((ChunkCache)(Object)this).getWorld())==null ? original : Integer.MIN_VALUE;
    }

    @ModifyConstant(method={"getSkyBlockTypeBrightness","getSpecialBlockBrightness"},
            constant=@Constant(intValue=255,ordinal=0),require=2,allow=2)
    private int highway$lightCeiling(int original) {
        return ExtendedChunk.layout(((ChunkCache)(Object)this).getWorld())==null ? original : Integer.MAX_VALUE;
    }

    @ModifyConstant(method="getLightValueExt",constant=@Constant(intValue=256))
    private int highway$lightEnd(int original) {
        return ExtendedChunk.layout(((ChunkCache)(Object)this).getWorld())==null ? original : Integer.MAX_VALUE;
    }

    @ModifyConstant(method="getHeight",constant=@Constant(intValue=256))
    private int highway$height(int original) {
        var layout = ExtendedChunk.layout(((ChunkCache)(Object)this).getWorld());
        return layout==null ? original : layout.physical().height();
    }

    @Inject(method="getBlockId",cancellable=true,at=@At("HEAD"))
    private void highway$id(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (ExtendedChunk.layout(((ChunkCache)(Object)this).getWorld())!=null) {
            var state = highway$cachedState(x,y,z);
            ci.setReturnValue(state.isAir() ? 0 : state.getBlock().blockID);
        }
    }

    @Inject(method="getBlockMetadata",cancellable=true,at=@At("HEAD"))
    private void highway$meta(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (ExtendedChunk.layout(((ChunkCache)(Object)this).getWorld())!=null)
            ci.setReturnValue(highway$cachedState(x,y,z).getMetadata());
    }

    @Override public BlockState highway$cachedState(int x, int y, int z) {
        int cx = (x >> 4) - chunkX, cz = (z >> 4) - chunkZ;
        var layout = ExtendedChunk.layout(((ChunkCache)(Object)this).getWorld());
        if (layout==null ? y<0 || y>=256 : !layout.physical().contains(y)) return BlockState.AIR;
        if (cx < 0 || cx >= chunkArray.length || cz < 0 || cz >= chunkArray[cx].length)
            return BlockState.AIR;
        var chunk = chunkArray[cx][cz];
        if (chunk == null || chunk.isEmpty()) return BlockState.AIR;
        var section = chunk.getBlockStorageArray()[ExtendedChunk.index(chunk,y)];
        return section == null ? BlockState.AIR :
                ((WideSection) (Object) section).highway$state(x & 15, y & 15, z & 15);
    }
}

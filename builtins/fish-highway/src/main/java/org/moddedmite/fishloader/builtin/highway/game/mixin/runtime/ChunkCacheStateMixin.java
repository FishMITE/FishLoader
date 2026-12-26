package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Chunk;
import net.minecraft.ChunkCache;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.WideSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ChunkCache.class)
public abstract class ChunkCacheStateMixin implements Highway.CachedStates {
    @Shadow private int chunkX;
    @Shadow private int chunkZ;
    @Shadow private Chunk[][] chunkArray;

    @Override public BlockState highway$cachedState(int x, int y, int z) {
        int cx = (x >> 4) - chunkX, cz = (z >> 4) - chunkZ;
        if (y < 0 || y >= 256 || cx < 0 || cx >= chunkArray.length || cz < 0 || cz >= chunkArray[cx].length)
            return BlockState.AIR;
        var chunk = chunkArray[cx][cz];
        if (chunk == null || chunk.isEmpty()) return BlockState.AIR;
        var section = chunk.getBlockStorageArray()[y >> 4];
        return section == null ? BlockState.AIR :
                ((WideSection) (Object) section).highway$state(x & 15, y & 15, z & 15);
    }
}

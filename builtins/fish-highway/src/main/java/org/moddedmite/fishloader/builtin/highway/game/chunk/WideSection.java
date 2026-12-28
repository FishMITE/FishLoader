package org.moddedmite.fishloader.builtin.highway.game.chunk;

import org.moddedmite.fishloader.builtin.highway.game.block.BlockDiagnostics;

import net.minecraft.ExtendedBlockStorage;
import net.minecraft.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Optional section channels use y, z, x order. Array accessors return detached Anvil snapshots. */
public interface WideSection {
    boolean highway$hasPalette();
    int highway$payloadBytes();
    BlockDiagnostics.Section highway$layout();
    int[] highway$blocks();
    int[] highway$extensions();
    int highway$extension(int index);
    void highway$extension(int index, int encoded);

    default BlockState highway$state(int x, int y, int z) {
        var section = (ExtendedBlockStorage) (Object) this;
        int id = section.getExtBlockID(x, y, z);
        if (id == 0) return BlockState.AIR;
        int meta = section.getExtBlockMetadata(x, y, z);
        int encoded = highway$extension(y << 8 | z << 4 | x);
        return encoded == 0 ? BlockState.of(Block.blocksList[id], meta)
                : new BlockState(Block.blocksList[id], meta, encoded - 1);
    }

    default void highway$store(int x, int y, int z, BlockState state) {
        int fallback = BlockState.of(state.getBlock(), state.getMetadata()).extension();
        highway$extension(y << 8 | z << 4 | x, state.extension() == fallback ? 0 : state.extension() + 1);
    }

    void highway$reset();
    void highway$load(int[] blocks);
}

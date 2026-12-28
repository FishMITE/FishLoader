package org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain;

import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;

import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import net.minecraft.Chunk;
import net.minecraft.ExtendedBlockStorage;
import net.minecraft.World;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

/** Runs on newly generated terrain, before lighting. Do not load neighboring chunks from this callback. */
@FunctionalInterface
public interface TerrainPass {
    void generate(World world, Terrain terrain);

    /** Local x/z in 0..15 and absolute y within the physical dimension. No neighbor updates or block entity creation. */
    final class Terrain {
        private final Chunk chunk;

        public Terrain(Chunk chunk) { this.chunk = Objects.requireNonNull(chunk); }

        public int chunkX() { return chunk.xPosition; }
        public int chunkZ() { return chunk.zPosition; }

        private ExtendedBlockStorage section(int x, int y, int z) {
            Objects.checkIndex(x, 16);
            Objects.checkIndex(z, 16);
            if (ExtendedChunk.of(chunk)==null) Objects.checkIndex(y,256);
            return chunk.getBlockStorageArray()[ExtendedChunk.index(chunk,y)];
        }

        public BlockState get(int x, int y, int z) {
            var section = section(x, y, z);
            if (section == null) return BlockState.AIR;
            return ((WideSection) (Object) section).highway$state(x, y & 15, z);
        }

        public void set(int x, int y, int z, BlockState state) {
            var section = section(x, y, z);
            if (!state.isAir() && state.getBlock().hasTileEntity()) {
                throw new IllegalArgumentException("Terrain requires a block without a block entity");
            }
            if (section == null) {
                if (state.isAir()) return;
                section = new ExtendedBlockStorage(y & ~15, chunk.worldObj.hasSkylight());
                chunk.getBlockStorageArray()[ExtendedChunk.index(chunk,y)] = section;
            }
            section.setExtBlockID(x, y & 15, z, state.isAir() ? 0 : state.getBlock().blockID);
            section.setExtBlockMetadata(x, y & 15, z, state.getMetadata());
            if (!state.isAir()) ((WideSection) (Object) section).highway$store(x, y & 15, z, state);
        }
    }
}

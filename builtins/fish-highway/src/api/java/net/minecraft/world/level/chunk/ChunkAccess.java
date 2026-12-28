package net.minecraft.world.level.chunk;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;
import net.minecraft.world.ticks.TickContainerAccess;

/** Valid during buildTerrain only. Block writes use local X/Z and absolute Y. Tags are copied. */
public interface ChunkAccess<S,T> {
    void setBlockState(int localX, int blockY, int localZ, S state);
    void setBlockEntityNbt(T tag);
    void addEntity(T tag);
    void markPosForPostProcessing(int localX, int blockY, int localZ);
    /** Inclusive minXYZ/maxXYZ for the whole structure followed by intersecting pieces. */
    void addStructureBounds(String key, int[] boxes);
    void setStartForStructure(StructureStartData start);
    void addReferenceForStructure(String key, int startChunkX, int startChunkZ);
    TickContainerAccess getBlockTicks();
    TickContainerAccess getFluidTicks();
}

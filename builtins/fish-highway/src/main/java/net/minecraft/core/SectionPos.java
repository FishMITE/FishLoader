package net.minecraft.core;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Absolute section coordinates. Network-local positions use X/Z/Y nibble order. */
public record SectionPos(int x,int y,int z) {
    public static final StreamCodec<StreamCodec.IO, SectionPos> STREAM_CODEC =
            ByteBufCodecs.LONG.map(SectionPos::of, SectionPos::asLong);
    public static final int SECTION_BITS = 4;
    public static final int SECTION_SIZE = 16;
    public static final int SECTION_MASK = 15;
    public static final int SECTION_BLOCK_COUNT = 4096;

    public static long asLong(int x, int y, int z) {
        return ((long)x & 0x3fffff) << 42 | ((long)z & 0x3fffff) << 20 | (y & 0xfffff);
    }
    public long asLong() { return asLong(x, y, z); }
    public static SectionPos of(long packed) {
        return of((int)(packed >> 42), (int)(packed << 44 >> 44), (int)(packed << 22 >> 42));
    }

    public static SectionPos of(int x,int y,int z) { return new SectionPos(x,y,z); }
    public static SectionPos of(BlockPos pos) {
        return of(blockToSectionCoord(pos.getX()),blockToSectionCoord(pos.getY()),blockToSectionCoord(pos.getZ()));
    }

    public static int blockToSectionCoord(int coord) { return coord >> SECTION_BITS; }
    public static int sectionToBlockCoord(int coord) { return coord << SECTION_BITS; }
    public static int sectionToBlockCoord(int coord, int offset) { return sectionToBlockCoord(coord) + offset; }
    public static int sectionRelative(int coord) { return coord & SECTION_MASK; }
    public static short sectionRelativePos(BlockPos pos) {
        return (short)(sectionRelative(pos.getX())<<8 | sectionRelative(pos.getZ())<<4 | sectionRelative(pos.getY()));
    }
    public static int sectionRelativeX(short pos) { return pos>>8 & SECTION_MASK; }
    public static int sectionRelativeY(short pos) { return pos & SECTION_MASK; }
    public static int sectionRelativeZ(short pos) { return pos>>4 & SECTION_MASK; }
    public BlockPos relativeToBlockPos(short pos) {
        return new BlockPos(sectionToBlockCoord(x)+sectionRelativeX(pos),sectionToBlockCoord(y)+sectionRelativeY(pos),
                sectionToBlockCoord(z)+sectionRelativeZ(pos));
    }
}

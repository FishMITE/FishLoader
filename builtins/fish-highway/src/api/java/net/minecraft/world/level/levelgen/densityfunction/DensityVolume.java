package net.minecraft.world.level.levelgen.densityfunction;

import java.util.Objects;

/** Dimensions are sample counts. Origins and positive steps are in absolute block coordinates. */
public record DensityVolume(int sizeX, int sizeY, int sizeZ, int minBlockX, int minBlockY, int minBlockZ,
                            int stepBlockX, int stepBlockY, int stepBlockZ) {
    public DensityVolume {
        checkAxis(sizeX, minBlockX, stepBlockX);
        checkAxis(sizeY, minBlockY, stepBlockY);
        checkAxis(sizeZ, minBlockZ, stepBlockZ);
        if ((long) sizeX * sizeY > Integer.MAX_VALUE / sizeZ) {
            throw new IllegalArgumentException("Too many samples");
        }
    }

    public DensityVolume(int sizeX, int sizeY, int sizeZ, int minBlockX, int minBlockY, int minBlockZ) {
        this(sizeX, sizeY, sizeZ, minBlockX, minBlockY, minBlockZ, 1, 1, 1);
    }

    private static void checkAxis(int count, int min, int step) {
        if (count <= 0 || step <= 0 || min + (count - 1L) * step > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid sample axis " + count + " at " + min + " step " + step);
        }
    }

    public int size() { return sizeX * sizeY * sizeZ; }
    public int blockX(int x) { return minBlockX + Objects.checkIndex(x, sizeX) * stepBlockX; }
    public int blockY(int y) { return minBlockY + Objects.checkIndex(y, sizeY) * stepBlockY; }
    public int blockZ(int z) { return minBlockZ + Objects.checkIndex(z, sizeZ) * stepBlockZ; }

    /** Y varies fastest, then Z, then X. Arguments are sample indices. */
    public int index(int x, int y, int z) {
        return Objects.checkIndex(y, sizeY)
                + (Objects.checkIndex(z, sizeZ) + Objects.checkIndex(x, sizeX) * sizeZ) * sizeY;
    }

    public static final int NO_BLOCK = -1;
    public int strideX() { return sizeZ * sizeY; }
    public int strideY() { return 1; }
    public int strideZ() { return sizeY; }
    public int maxBlockX() { return blockX(sizeX - 1); }
    public int maxBlockY() { return blockY(sizeY - 1); }
    public int maxBlockZ() { return blockZ(sizeZ - 1); }
    public int indexUnchecked(int x, int y, int z) { return y + (z + x * sizeZ) * sizeY; }

    public int indexOfBlock(int x, int y, int z) {
        if (x < minBlockX || x > maxBlockX() || y < minBlockY || y > maxBlockY()
                || z < minBlockZ || z > maxBlockZ()) return NO_BLOCK;
        long dx = (long) x - minBlockX, dy = (long) y - minBlockY, dz = (long) z - minBlockZ;
        if (dx % stepBlockX != 0 || dy % stepBlockY != 0 || dz % stepBlockZ != 0) return NO_BLOCK;
        return indexUnchecked((int) (dx / stepBlockX), (int) (dy / stepBlockY), (int) (dz / stepBlockZ));
    }

    public boolean fitsOnGrid(int x, int y, int z) {
        return minBlockX % x == 0 && minBlockY % y == 0 && minBlockZ % z == 0
                && (sizeX == 1 || stepBlockX % x == 0) && (sizeY == 1 || stepBlockY % y == 0)
                && (sizeZ == 1 || stepBlockZ % z == 0);
    }
}

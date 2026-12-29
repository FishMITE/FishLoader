package net.minecraft.world.level.levelgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.Piece;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Terrain adaptation matching Minecraft 26.4 Beardifier (NONE, BURY, BEARD_THIN, BEARD_BOX, ENCAPSULATE). */
public final class Beardifier implements DensitySampler {
    private record Rigid(Piece<?> piece, TerrainAdjustment adjustment) {}

    private final List<Rigid> rigids;

    public Beardifier(List<? extends StructureStart<?>> starts) {
        var list = new ArrayList<Rigid>();
        for (var start : starts) {
            if (start.adjustment() == TerrainAdjustment.NONE) continue;
            for (var piece : start.pieces()) {
                if (!piece.terrainMatching()) {
                    list.add(new Rigid(piece, start.adjustment()));
                }
            }
        }
        this.rigids = List.copyOf(list);
    }

    public DensitySampler addTo(DensitySampler base) {
        if (this.rigids.isEmpty()) return base;
        return new DensitySampler() {
            @Override
            public float sampleValue(int x, int y, int z) {
                return base.sampleValue(x, y, z) + Beardifier.this.sampleValue(x, y, z);
            }

            @Override
            public float[] sampleColumn(int x, int z, HeightRange range) {
                float[] column = base.sampleColumn(x, z, range);
                for (int i = 0; i < column.length; i++) {
                    column[i] += Beardifier.this.sampleValue(x, range.minY() + i, z);
                }
                return column;
            }

            @Override
            public void sampleVolume(DensityVolume volume, float[] values) {
                base.sampleVolume(volume, values);
                Beardifier.this.addToVolume(volume, values);
            }
        };
    }

    @Override
    public void sampleVolume(DensityVolume volume, float[] values) {
        if (values.length < volume.size()) {
            throw new IllegalArgumentException("Output buffer too small");
        }
        java.util.Arrays.fill(values, 0, volume.size(), 0.0f);
        addToVolume(volume, values);
    }

    private void addToVolume(DensityVolume volume, float[] values) {
        if (this.rigids.isEmpty()) return;
        int minX = volume.minBlockX(), minY = volume.minBlockY(), minZ = volume.minBlockZ();
        int uMinX = volume.sizeX(), uMaxX = -1;
        int uMinY = volume.sizeY(), uMaxY = -1;
        int uMinZ = volume.sizeZ(), uMaxZ = -1;

        for (var rigid : this.rigids) {
            BoundingBox b = rigid.piece.bounds();
            int pad = rigid.adjustment == TerrainAdjustment.ENCAPSULATE ? 12 : 12;
            int bx0 = firstIndex(minX, volume.stepBlockX(), b.minX() - pad);
            int bx1 = lastIndex(minX, volume.stepBlockX(), volume.sizeX(), b.maxX() + pad);
            int by0 = firstIndex(minY, volume.stepBlockY(), b.minY() - pad);
            int by1 = lastIndex(minY, volume.stepBlockY(), volume.sizeY(), b.maxY() + pad);
            int bz0 = firstIndex(minZ, volume.stepBlockZ(), b.minZ() - pad);
            int bz1 = lastIndex(minZ, volume.stepBlockZ(), volume.sizeZ(), b.maxZ() + pad);
            if (bx0 <= bx1 && by0 <= by1 && bz0 <= bz1) {
                uMinX = Math.min(uMinX, bx0); uMaxX = Math.max(uMaxX, bx1);
                uMinY = Math.min(uMinY, by0); uMaxY = Math.max(uMaxY, by1);
                uMinZ = Math.min(uMinZ, bz0); uMaxZ = Math.max(uMaxZ, bz1);
            }
            for (var joint : rigid.piece.connectors()) {
                var p = joint.pos();
                int jx0 = firstIndex(minX, volume.stepBlockX(), p.x() - 12);
                int jx1 = lastIndex(minX, volume.stepBlockX(), volume.sizeX(), p.x() + 11);
                int jy0 = firstIndex(minY, volume.stepBlockY(), p.y() - 12);
                int jy1 = lastIndex(minY, volume.stepBlockY(), volume.sizeY(), p.y() + 11);
                int jz0 = firstIndex(minZ, volume.stepBlockZ(), p.z() - 12);
                int jz1 = lastIndex(minZ, volume.stepBlockZ(), volume.sizeZ(), p.z() + 11);
                if (jx0 <= jx1 && jy0 <= jy1 && jz0 <= jz1) {
                    uMinX = Math.min(uMinX, jx0); uMaxX = Math.max(uMaxX, jx1);
                    uMinY = Math.min(uMinY, jy0); uMaxY = Math.max(uMaxY, jy1);
                    uMinZ = Math.min(uMinZ, jz0); uMaxZ = Math.max(uMaxZ, jz1);
                }
            }
        }
        if (uMinX > uMaxX || uMinY > uMaxY || uMinZ > uMaxZ) return;

        for (int ix = uMinX; ix <= uMaxX; ix++) {
            int wx = volume.blockX(ix);
            for (int iz = uMinZ; iz <= uMaxZ; iz++) {
                int wz = volume.blockZ(iz);
                for (int iy = uMinY; iy <= uMaxY; iy++) {
                    int wy = volume.blockY(iy);
                    float delta = sampleValue(wx, wy, wz);
                    if (delta != 0.0f) {
                        values[volume.indexUnchecked(ix, iy, iz)] += delta;
                    }
                }
            }
        }
    }

    private static int firstIndex(int minBlock, int step, int targetMin) {
        if (targetMin <= minBlock) return 0;
        long delta = (long) targetMin - minBlock;
        long idx = (delta + step - 1) / step;
        return idx > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) idx;
    }

    private static int lastIndex(int minBlock, int step, int size, int targetMax) {
        if (targetMax < minBlock) return -1;
        long delta = (long) targetMax - minBlock;
        return (int) Math.min(size - 1L, delta / step);
    }

    @Override
    public float sampleValue(int x, int y, int z) {
        double value = 0;
        for (var rigid : this.rigids) {
            var b = rigid.piece.bounds();
            int dx = Math.max(0, Math.max(b.minX() - x, x - b.maxX()));
            int dz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
            int dyToGround = y - b.minY();
            value += switch (rigid.adjustment) {
                case NONE -> 0.0;
                case BEARD_THIN -> 0.8 * kernel(dx, dyToGround, dz);
                case BEARD_BOX -> {
                    int dy = Math.max(0, Math.max(b.minY() - y, y - b.maxY()));
                    yield 0.8 * kernelWithGround(dx, dy, dz, dyToGround);
                }
                case BURY -> buryContribution(dx, dyToGround / 2.0, dz);
                case ENCAPSULATE -> {
                    int dy = Math.max(0, Math.max(b.minY() - y, y - b.maxY()));
                    yield 0.8 * buryContribution(dx / 2.0, dy / 2.0, dz / 2.0);
                }
            };
            for (var joint : rigid.piece.connectors()) {
                var p = joint.pos();
                value += 0.4 * kernel(x - p.x(), y - p.y(), z - p.z());
            }
        }
        return (float) value;
    }

    private static double buryContribution(double dx, double dy, double dz) {
        double distSq = dx * dx + dy * dy + dz * dz;
        return distSq >= 36.0 ? 0.0 : 1.0 - Math.sqrt(distSq) / 6.0;
    }

    private static double kernel(int x, int y, int z) {
        if (x < -12 || x >= 12 || y < -12 || y >= 12 || z < -12 || z >= 12) return 0;
        double dy = y + 0.5, d = x * x + dy * dy + z * z;
        return -dy / Math.sqrt(2 * d) * Math.exp(-d / 16);
    }

    private static double kernelWithGround(int x, int y, int z, int yToGround) {
        if (x < -12 || x >= 12 || y < -12 || y >= 12 || z < -12 || z >= 12) return 0;
        double dy = yToGround + 0.5, d = x * x + dy * dy + z * z;
        double radial = x * x + y * y + z * z;
        return -dy / Math.sqrt(2 * d) * Math.exp(-radial / 16);
    }
}

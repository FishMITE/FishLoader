package net.minecraft.world.level.levelgen.feature;

import java.util.Objects;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record LakeFeature<S>(TerrainStateSampler<S> fluid, TerrainStateSampler<S> barrier, S air) implements Feature<S> {
    public LakeFeature(TerrainStateSampler<S> fluid, TerrainStateSampler<S> barrier) {
        this(fluid, barrier, null);
    }

    public LakeFeature {
        Objects.requireNonNull(fluid);
    }

    @Override
    public boolean place(GenerationRegion<S> region, RandomSource random, Pos origin) {
        Pos base = origin.offset(-8, -4, -8);
        if (base.y() <= region.heights().minY() + 4) return false;
        boolean[] mask = new boolean[16 * 16 * 8];
        int blobs = random.nextInt(4) + 4;
        for (int i = 0; i < blobs; i++) {
            double rx = random.nextDouble() * 6.0 + 3.0;
            double ry = random.nextDouble() * 4.0 + 2.0;
            double rz = random.nextDouble() * 6.0 + 3.0;
            double cx = random.nextDouble() * (16.0 - rx - 2.0) + 1.0 + rx / 2.0;
            double cy = random.nextDouble() * (8.0 - ry - 4.0) + 2.0 + ry / 2.0;
            double cz = random.nextDouble() * (16.0 - rz - 2.0) + 1.0 + rz / 2.0;
            for (int x = 1; x < 15; x++) {
                for (int z = 1; z < 15; z++) {
                    for (int y = 1; y < 7; y++) {
                        double dx = (x - cx) / (rx / 2.0);
                        double dy = (y - cy) / (ry / 2.0);
                        double dz = (z - cz) / (rz / 2.0);
                        if (dx * dx + dy * dy + dz * dz < 1.0) {
                            mask[(x * 16 + z) * 8 + y] = true;
                        }
                    }
                }
            }
        }
        var ctx = PlacementContext.of(region);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 8; y++) {
                    if (!mask[(x * 16 + z) * 8 + y]) continue;
                    Pos p = base.offset(x, y, z);
                    if (!p.writable(region)) continue;
                    if (y < 4) {
                        region.set(p.x(), p.y(), p.z(), this.fluid.getState(region, random, p));
                    } else if (this.air != null && !ctx.isAir(region.get(p.x(), p.y(), p.z()))) {
                        region.set(p.x(), p.y(), p.z(), this.air);
                    }
                }
            }
        }
        if (this.barrier != null) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = 0; y < 8; y++) {
                        if (mask[(x * 16 + z) * 8 + y]) continue;
                        boolean touches = (x < 15 && mask[((x + 1) * 16 + z) * 8 + y])
                                || (x > 0 && mask[((x - 1) * 16 + z) * 8 + y])
                                || (z < 15 && mask[(x * 16 + (z + 1)) * 8 + y])
                                || (z > 0 && mask[(x * 16 + (z - 1)) * 8 + y])
                                || (y < 7 && mask[(x * 16 + z) * 8 + (y + 1)])
                                || (y > 0 && mask[(x * 16 + z) * 8 + (y - 1)]);
                        if (!touches) continue;
                        Pos p = base.offset(x, y, z);
                        if (p.writable(region) && (y >= 4 || ctx.isSolid(region.get(p.x(), p.y(), p.z())))) {
                            region.set(p.x(), p.y(), p.z(), this.barrier.getState(region, random, p));
                        }
                    }
                }
            }
        }
        return true;
    }
}

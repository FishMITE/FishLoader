package net.minecraft.world.level.levelgen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

public record ChunkTerrainBuilder<S>(DensitySampler density, Aquifer aquifer, Palette<S> palette,
                                     Biomes biomes, MaterialRules.Rule<S> materials, SurfaceContext surface) {
    public ChunkTerrainBuilder(DensitySampler density, Aquifer aquifer, Palette<S> palette,
                               Biomes biomes, MaterialRules.Rule<S> materials) {
        this(density, aquifer, palette, biomes, materials, SurfaceContext.DEFAULT);
    }

    public interface SurfaceContext {
        SurfaceContext DEFAULT = new SurfaceContext() {};
        default int surfaceDepth(int x, int z) { return 3; }
        default double surfaceSecondary(int x, int z) { return 0.0; }
        default int preliminarySurface(int x, int z) { return Integer.MIN_VALUE; }
    }

    public record Palette<S>(S air, S water, S lava, S rock, Predicate<S> solid, Predicate<S> uncarvable) {}
    public interface Biomes { Object at(int x, int y, int z); }
    public interface Extension<S> { S apply(int x, int y, int z, S state, NoiseColumn base); }
    public record FluidUpdate(int x, int y, int z) {}
    public record Result(List<NoiseColumn> base, Heightmap surface, Heightmap floor, List<FluidUpdate> updates) {
        public Heightmap heightmap(Heightmap.Types type) {
            return type == Heightmap.Types.WORLD_SURFACE_WG ? surface : floor;
        }
    }

    public NoiseColumn getBaseColumn(int x, int z, HeightRange heights) {
        return NoiseColumn.sample(density,aquifer,x,z,heights);
    }

    public Result fillChunk(GenerationRegion<S> region, int cx, int cz, CarvingMask mask, Extension<S> extension) {
        if (!region.canWriteChunk(cx,cz)) throw new IllegalArgumentException("Chunk outside write radius");
        var heights = region.heights();
        var updates = new ArrayList<FluidUpdate>();
        var columns = new ArrayList<NoiseColumn>(256);
        // A one-column halo keeps slopes independent of chunk generation order.
        var volume = new DensityVolume(18, heights.height(), 18, cx * 16 - 1, heights.minY(), cz * 16 - 1);
        float[] densities = density.sampleVolume(volume);
        int[][] top = new int[18][18];
        for (int z = 0; z < 18; z++) for (int x = 0; x < 18; x++) {
            if ((x == 0 || x == 17) && (z == 0 || z == 17)) continue;
            var column = NoiseColumn.sampleFromArray(densities, volume.indexUnchecked(x, 0, z),
                    aquifer, cx * 16 + x - 1, cz * 16 + z - 1, heights);
            top[x][z] = column.height(true);
            if (x > 0 && x < 17 && z > 0 && z < 17) columns.add(column);
        }
        for (int i = 0; i < 256; i++) {
            int u = i%16+1, v = i/16+1;
            int x = cx*16+u-1, z = cz*16+v-1;
            var column = columns.get(i);
            var carving = mask == null ? null : mask.getColumn(u - 1, v - 1);
            int above = 0, bottom = heights.endY(), water = Integer.MIN_VALUE;
            int surfaceDepth = surface.surfaceDepth(x, z);
            double surfaceSecondary = surface.surfaceSecondary(x, z);
            int preliminarySurface = surface.preliminarySurface(x, z);
            for (int y = heights.endY()-1; y >= heights.minY(); y--) {
                var cell = column.at(y);
                S material = null;
                if (cell.state() == Aquifer.State.SOLID) {
                    if (y < bottom) {
                        bottom = y;
                        while (bottom > heights.minY() && column.at(bottom-1).state() == Aquifer.State.SOLID) bottom--;
                    }
                    var context = new MaterialRules.Context(x,y,z,++above,y-bottom+1,water,
                            top[u+1][v]-top[u-1][v],top[u][v+1]-top[u][v-1],biomes.at(x,y,z),
                            surfaceDepth, surfaceSecondary, preliminarySurface);
                    material = materials.apply(context);
                    if (material == null) material = palette.rock;
                    if (carving != null && carving.isCarved(y) && !palette.uncarvable.test(material))
                        cell = aquifer.computeSubstance(x,y,z,0);
                }
                S state = switch (cell.state()) {
                    case SOLID -> material;
                    case WATER -> palette.water;
                    case LAVA -> palette.lava;
                    case AIR -> palette.air;
                };
                if (cell.state() != Aquifer.State.SOLID) {
                    above = 0;
                    if (cell.state() == Aquifer.State.AIR) water = Integer.MIN_VALUE;
                    else if (water == Integer.MIN_VALUE) water = y+1;
                }
                if (extension != null) state = extension.apply(x,y,z,state,column);
                region.set(x,y,z,state);
                if (cell.update() && (state.equals(palette.water) || state.equals(palette.lava)))
                    updates.add(new FluidUpdate(x,y,z));
            }
        }
        return new Result(List.copyOf(columns), new Heightmap(region,cx,cz,s -> !s.equals(palette.air)),
                new Heightmap(region,cx,cz,palette.solid), List.copyOf(updates));
    }
}

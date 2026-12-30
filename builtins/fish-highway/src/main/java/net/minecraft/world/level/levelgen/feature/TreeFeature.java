package net.minecraft.world.level.levelgen.feature;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

/** Small straight-trunk tree. Validate the entire footprint before committing any blocks. */
public record TreeFeature<S>(int minHeight, int extraHeight, int radius, TerrainPredicate<S> ground,
                             TerrainPredicate<S> replaceable, TerrainStateSampler<S> trunk,
                             TerrainStateSampler<S> foliage, TerrainStateSampler<S> roots,
                             List<Feature<S>> decorators, int secondHeight, int crownHeight) implements Feature<S> {
    public TreeFeature(int minHeight, int extraHeight, int radius, TerrainPredicate<S> ground,
                       TerrainPredicate<S> replaceable, TerrainStateSampler<S> trunk,
                       TerrainStateSampler<S> foliage, TerrainStateSampler<S> roots, List<Feature<S>> decorators) {
        this(minHeight,extraHeight,radius,ground,replaceable,trunk,foliage,roots,decorators,0,2);
    }

    public TreeFeature {
        if (minHeight < 2 || extraHeight < 0 || radius < 1 || radius > 16 || secondHeight < 0
                || (long)minHeight+extraHeight+secondHeight > 4096 || crownHeight < 0 || crownHeight > minHeight) throw new IllegalArgumentException("Invalid tree size");
        decorators = List.copyOf(decorators);
    }

    @Override public boolean place(GenerationRegion<S> region, RandomSource r, Pos origin) {
        var base = origin.offset(0,-1,0);
        if (!origin.writable(region) || !region.heights().contains(base.y()) || !ground.test(region,base)) return false;
        int height = minHeight + (extraHeight == 0 ? 0 : r.nextInt(extraHeight+1));
        if (secondHeight > 0) height += r.nextInt(secondHeight+1);
        if ((long)origin.y()+height >= region.heights().endY()) return false;
        Map<Pos,TerrainStateSampler<S>> plan = new LinkedHashMap<>();
        if (roots != null) plan.put(base,roots);
        for (int i = 0; i < height; i++) plan.put(origin.offset(0,i,0),trunk);
        for (int layer = 0; layer <= crownHeight; layer++) {
            int width = layer == 0 ? radius-1 : radius;
            for (int x = -width; x <= width; x++) for (int z = -width; z <= width; z++) {
                if (width > 0 && Math.abs(x) == width && Math.abs(z) == width && r.nextBoolean()) continue;
                plan.putIfAbsent(origin.offset(x,height-layer,z),foliage);
            }
        }
        for (Pos p : plan.keySet())
            if (!p.writable(region) || !p.equals(base) && !replaceable.test(region,p)) return false;
        plan.forEach((p,state) -> region.set(p.x(),p.y(),p.z(),state.getState(region,r,p)));
        for (var decorator : decorators) decorator.place(region,r,origin);
        return true;
    }
}

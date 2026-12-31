package net.minecraft.world.level.levelgen.feature;

import java.util.LinkedHashMap;
import net.minecraft.world.level.levelgen.data.FeatureData;
import net.minecraft.resources.Identifier;
import java.util.Map;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.feature.stateproviders.TerrainStateSampler;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

/** Small straight-trunk tree. Validate the entire footprint before committing any blocks. */
public record TreeFeature<S>(FeatureData.StraightTrunk stem, FeatureData.BlobFoliage crown,
                             FeatureData.TwoLayers size, boolean ignoreVines, TerrainStateSampler<S> trunk,
                             TerrainStateSampler<S> foliage, TerrainStateSampler<S> below) implements Feature<S> {
    private static final Identifier VINES = Identifier.withDefaultNamespace("vines");

    @Override public boolean place(GenerationRegion<S> region, RandomSource r, Pos origin) {
        var base = origin.offset(0,-1,0);
        var context = PlacementContext.of(region);
        if (!base.writable(region) || !context.isSolid(region.get(base.x(), base.y(), base.z()))) return false;
        int height = stem.baseHeight() + r.nextInt(stem.heightRandA()+1) + r.nextInt(stem.heightRandB()+1);
        if ((long)origin.y()+height+Math.max(1, crown.offset()) >= region.heights().endY()) return false;
        for (int y = 0; y <= height+1; y++) {
            int width = y < size.limit() ? size.lowerSize() : size.upperSize();
            for (int x = -width; x <= width; x++) for (int z = -width; z <= width; z++) {
                Pos pos = origin.offset(x,y,z);
                if (!pos.writable(region)) return false;
                var state = region.get(pos.x(), pos.y(), pos.z());
                if (!context.isAir(state) && !context.isReplaceable(state)) return false;
                if (!ignoreVines && context.matchesTag(VINES, state)) return false;
            }
        }
        Map<Pos,TerrainStateSampler<S>> plan = new LinkedHashMap<>();
        plan.put(base,below);
        for (int i = 0; i < height; i++) plan.put(origin.offset(0,i,0),trunk);
        for (int y = crown.offset(); y >= crown.offset()-crown.height(); y--) {
            int width = Math.max(0, crown.radius()-1-y/2);
            for (int x = -width; x <= width; x++) for (int z = -width; z <= width; z++) {
                if (Math.abs(x) == width && Math.abs(z) == width && (r.nextInt(2) == 0 || y == 0)) continue;
                Pos pos = origin.offset(x,height+y,z);
                if (!pos.writable(region)) continue;
                var state = region.get(pos.x(), pos.y(), pos.z());
                if (context.isAir(state) || context.isReplaceable(state)) plan.putIfAbsent(pos,foliage);
            }
        }
        plan.forEach((p,state) -> region.set(p.x(),p.y(),p.z(),state.getState(region,r,p)));
        return true;
    }
}

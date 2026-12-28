package net.minecraft.world.level.levelgen.placement;

import java.util.ArrayDeque;
import java.util.ArrayList;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record FeaturePlacer<S>(GenerationRegion<S> region) {
    public interface Trace { void visit(int modifierIndex, Pos input, int emitted); }
    private record Step(int index, Pos pos) {}

    public boolean place(PlacedFeature<S> feature, RandomSource random, Pos origin) {
        return place(feature,random,origin,(i,p,n) -> {});
    }

    /** Finish each modifier's random draws before traversing its children in emission order. */
    public boolean place(PlacedFeature<S> feature, RandomSource random, Pos origin, Trace trace) {
        var pending = new ArrayDeque<Step>();
        var children = new ArrayList<Pos>();
        pending.push(new Step(0,origin));
        boolean placed = false;
        while (!pending.isEmpty()) {
            var step = pending.pop();
            if (step.index == feature.placement().size()) {
                boolean success = feature.feature().place(region,random,step.pos);
                trace.visit(step.index,step.pos,success ? 1 : 0);
                placed |= success;
            } else {
                children.clear();
                feature.placement().get(step.index).modify(region,random,step.pos,children::add);
                trace.visit(step.index,step.pos,children.size());
                for (int i = children.size()-1; i >= 0; i--)
                    pending.push(new Step(step.index+1,children.get(i)));
            }
        }
        return placed;
    }
}

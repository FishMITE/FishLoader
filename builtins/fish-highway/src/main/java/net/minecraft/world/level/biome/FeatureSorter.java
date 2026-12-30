package net.minecraft.world.level.biome;

import java.util.*;
import net.minecraft.world.level.levelgen.placement.BoundPlacement;

/** Input order breaks ties between unrelated features. Indices remain global after biome filtering. */
public final class FeatureSorter<S,B> {
    public record Step<S,B>(B biome, int step, List<BoundPlacement<S>> features) {
        public Step {
            if (step < 0) throw new IllegalArgumentException("Negative step");
            features = List.copyOf(features);
        }
    }
    public record Indexed<S,B>(int index, BoundPlacement<S> feature, Set<B> biomes) {}
    private final Map<Integer,List<Indexed<S,B>>> steps = new TreeMap<>();

    public FeatureSorter(List<Step<S,B>> input) {
        var groups = new TreeMap<Integer,List<Step<S,B>>>();
        for (var step : input) groups.computeIfAbsent(step.step,k -> new ArrayList<>()).add(step);
        groups.forEach((key,group) -> steps.put(key,sort(group)));
    }
    public Set<Integer> steps() { return Collections.unmodifiableSet(steps.keySet()); }
    public List<Indexed<S,B>> at(int step, Set<B> present) {
        return steps.getOrDefault(step,List.of()).stream()
                .filter(i -> !Collections.disjoint(i.biomes,present)).toList();
    }
    private List<Indexed<S,B>> sort(List<Step<S,B>> group) {
        var owners = new LinkedHashMap<BoundPlacement<S>,Set<B>>();
        var edges = new HashMap<BoundPlacement<S>,Set<BoundPlacement<S>>>();
        var degrees = new HashMap<BoundPlacement<S>,Integer>();
        for (var step : group) {
            BoundPlacement<S> previous = null;
            for (var feature : step.features) {
                owners.computeIfAbsent(feature,k -> new HashSet<>()).add(step.biome);
                degrees.putIfAbsent(feature,0);
                if (previous != null && !previous.equals(feature)
                        && edges.computeIfAbsent(previous,k -> new LinkedHashSet<>()).add(feature))
                    degrees.merge(feature,1,Integer::sum);
                previous = feature;
            }
        }
        var ready = new ArrayDeque<BoundPlacement<S>>();
        for (var f : owners.keySet()) if (degrees.get(f) == 0) ready.add(f);
        var ordered = new ArrayList<Indexed<S,B>>();
        while (!ready.isEmpty()) {
            var f = ready.remove();
            ordered.add(new Indexed<>(ordered.size(),f,Set.copyOf(owners.get(f))));
            for (var next : edges.getOrDefault(f,Set.of()))
                if (degrees.merge(next,-1,Integer::sum) == 0) ready.add(next);
        }
        if (ordered.size() != owners.size()) throw new IllegalArgumentException("Feature order cycle at step " + group.getFirst().step);
        return List.copyOf(ordered);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.client.creativetab;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

import java.util.*;

/** Sort display slots without renumbering the native array or moving either fixed control. */
public final class CreativeTabOrder {
    private CreativeTabOrder() {}

    public static List<Integer> sort(Registry<CreativeModeTab> registry) {
        int inventory = registry.getIdOrThrow(registry.getValueOrThrow(CreativeModeTabs.INVENTORY));
        int search = registry.getIdOrThrow(registry.getValueOrThrow(CreativeModeTabs.SEARCH));
        var edges = new LinkedHashMap<Integer, Set<Integer>>();
        int[] incoming = new int[registry.size()];
        for (int i = 0; i < incoming.length; i++)
            if (i != inventory && i != search) edges.put(i, new LinkedHashSet<>());

        int previous = -1;
        for (int id : edges.keySet()) {
            var tab = registry.byIdOrThrow(id);
            if (id < inventory) {
                if (previous >= 0) edges.get(previous).add(id);
                previous = id;
            } else {
                for (Identifier name : tab.getTabsBefore()) {
                    var source = registry.getValue(name);
                    if (source != null && edges.containsKey(registry.getId(source)))
                        edges.get(registry.getId(source)).add(id);
                }
                for (Identifier name : tab.getTabsAfter()) {
                    var target = registry.getValue(name);
                    if (target != null && edges.containsKey(registry.getId(target)))
                        edges.get(id).add(registry.getId(target));
                }
            }
        }
        edges.values().forEach(targets -> targets.forEach(id -> incoming[id]++));
        // Prefer a newly unlocked mod tab immediately after its anchor. Other ties use registration order.
        var ready = new PriorityQueue<Integer>(Comparator.comparingInt(id -> {
            if (id < inventory) return id;
            if (incoming[id] > 0) return id - registry.size();
            return edges.get(id).isEmpty() ? id + registry.size() : id;
        }));
        var remaining = incoming.clone();
        for (int id : edges.keySet()) if (remaining[id] == 0) ready.add(id);
        var order = new ArrayList<Integer>();
        while (!ready.isEmpty()) {
            int id = ready.remove();
            order.add(id);
            for (int next : edges.get(id)) if (--remaining[next] == 0) ready.add(next);
        }
        if (order.size() != edges.size()) {
            var blocked = edges.keySet().stream().filter(id -> remaining[id] > 0)
                    .map(id -> registry.getKey(registry.byIdOrThrow(id))).toList();
            throw new IllegalStateException("Creative tab ordering cycle blocks " + blocked);
        }
        return List.copyOf(order);
    }
}

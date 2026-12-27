package org.moddedmite.fishloader.builtin.highway.api;

import java.util.*;
import java.util.random.RandomGenerator;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;

/** Validate all paths before consuming randomness, including branches with zero probability. */
public final class LootTables {
    private final Map<Identifier,LootDefinition> tables;
    private final Map<Identifier,Plan> plans = new HashMap<>();
    private record Plan(Set<Kind> contexts, long work, int depth) {}

    public LootTables(Map<Identifier,LootDefinition> tables) {
        this.tables = Map.copyOf(tables);
        for (var id : tables.keySet()) plan(id, new LinkedHashSet<>());
    }

    private Plan plan(Identifier id, Set<Identifier> path) {
        if (plans.containsKey(id)) return plans.get(id);
        if (path.size() >= 32 || !path.add(id)) throw new IllegalArgumentException("Recursive or deep loot path " + path + " -> " + id);
        var table = tables.get(id);
        if (table == null) throw new IllegalArgumentException("Missing loot table in " + path);
        var kinds = EnumSet.allOf(Kind.class);
        long work = 1;
        int depth = 1;
        for (var pool : table.pools()) {
            for (var condition : pool.conditions()) {
                switch (condition.type()) {
                    case "fish:state", "fish:metadata", "fish:tool", "fish:exploded" -> kinds.retainAll(Set.of(Kind.BLOCK));
                    case "fish:killer", "minecraft:killed_by_player" -> kinds.retainAll(Set.of(Kind.ENTITY));
                }
            }
            long nested = 0;
            for (var entry : pool.entries()) {
                if (entry.type().equals("minecraft:loot_table")) {
                    var child = plan(entry.id(),path);
                    kinds.retainAll(child.contexts);
                    nested = Math.max(nested,child.work);
                    depth = Math.max(depth,1 + child.depth);
                }
            }
            work += pool.conditions().size() + pool.rolls() * (pool.entries().size() + nested);
            if (work > 65536 || depth > 32 || kinds.isEmpty())
                throw new IllegalArgumentException("Excessive loot expansion or incompatible contexts " + path);
        }
        path.remove(id);
        var plan = new Plan(kinds,work,depth);
        plans.put(id,plan);
        return plan;
    }

    public long work(Identifier id) {
        var plan = plans.get(id);
        if (plan == null) throw new IllegalArgumentException("Missing loot table " + id);
        return plan.work;
    }

    public boolean supports(Identifier id, Kind kind) {
        var plan = plans.get(id);
        return plan != null && plan.contexts.contains(kind);
    }

    public void require(Identifier id, Kind kind) {
        if (!supports(id, kind))
            throw new IllegalArgumentException("Missing table or incompatible context " + kind + " for " + id);
    }

    public List<Drop> roll(Identifier id, Context context, RandomGenerator random) {
        require(id,context.kind());
        var result = new ArrayList<Drop>();
        append(id,context,Objects.requireNonNull(random),result);
        return List.copyOf(result);
    }

    private void append(Identifier id, Context context, RandomGenerator random, List<Drop> result) {
        for (var pool : tables.get(id).pools()) {
            if (!pool.conditions().stream().allMatch(c -> c.matches(context,random))) continue;
            int total = pool.entries().stream().mapToInt(Entry::weight).sum();
            for (int i = 0; i < pool.rolls(); i++) {
                int ticket = random.nextInt(total);
                for (var entry : pool.entries()) {
                    ticket -= entry.weight();
                    if (ticket >= 0) continue;
                    switch (entry.type()) {
                        case "minecraft:item" -> result.add(new Drop(entry.id(),entry.count()));
                        case "minecraft:loot_table" -> append(entry.id(),context,random,result);
                    }
                    break;
                }
            }
        }
    }
}

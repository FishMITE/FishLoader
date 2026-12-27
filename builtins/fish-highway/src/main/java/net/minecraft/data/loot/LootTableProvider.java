package net.minecraft.data.loot;

import com.mojang.serialization.JsonOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ConditionalOutput;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;
import org.moddedmite.fishloader.builtin.highway.api.LootTables;

public final class LootTableProvider implements DataProvider {
    private final PackOutput.PathProvider paths;
    private final List<LootTableSubProvider> providers;

    public LootTableProvider(PackOutput output, LootTableSubProvider... providers) {
        paths = output.createPathProvider(PackOutput.Target.DATA_PACK,"loot_table");
        this.providers = List.of(providers);
    }

    @Override public String getName() { return "Loot Tables"; }

    @Override public CompletableFuture<?> run(CachedOutput sink) {
        var definitions = new TreeMap<Identifier,LootDefinition>();
        var conditions = new HashMap<Identifier, List<ICondition>>();
        ConditionalOutput<LootDefinition> collect = (id, table, guards) -> {
            if (definitions.putIfAbsent(id,table) != null) throw new IllegalArgumentException("Duplicate loot table " + id);
            conditions.put(id, List.copyOf(guards));
        };
        for (var provider : providers) provider.generate(collect);
        var tables = new LootTables(definitions);
        var writes = new ArrayList<CompletableFuture<?>>();
        definitions.forEach((id,table) -> {
            var cache = sink.withConditions(conditions.get(id));
            String path = id.getPath();
            if (path.startsWith("blocks/")) tables.require(id,LootDefinition.Kind.BLOCK);
            if (path.startsWith("entities/")) tables.require(id,LootDefinition.Kind.ENTITY);
            if (path.startsWith("chests/")) tables.require(id,LootDefinition.Kind.CHEST);
            for (int i = 0; i < table.pools().size(); i++) {
                var pool = table.pools().get(i);
                String prefix = "pools[" + i + "].";
                for (int j = 0; j < pool.entries().size(); j++) {
                    var entry = pool.entries().get(j);
                    if (entry.type().equals("minecraft:item"))
                        cache.item(id, prefix + "entries[" + j + "].name", entry.id());
                }
                for (int j = 0; j < pool.conditions().size(); j++) {
                    var condition = pool.conditions().get(j);
                    if (condition.value() instanceof Identifier target)
                        cache.registry(id, prefix + "conditions[" + j + "].id",
                                condition.type().equals("fish:tool") ? "item" : "entity_type", target, false, false);
                }
            }
            var json = LootDefinition.CODEC.encodeStart(JsonOps.INSTANCE,table).getOrThrow();
            writes.add(DataProvider.saveStable(cache,json,paths.json(id), conditions.get(id)));
        });
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }
}

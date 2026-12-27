package net.neoforged.neoforge.common.data;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;

/** One independent file per rule. No implicit legacy index. */
public abstract class GlobalLootModifierProvider implements DataProvider {
    private record Entry(ModifierData rule, List<ICondition> guards) {}
    private final Map<Identifier, Entry> entries = new TreeMap<>();
    private final PackOutput.PathProvider paths;
    private final CompletableFuture<HolderLookup.Provider> lookup;
    protected HolderLookup.Provider registries;

    protected GlobalLootModifierProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup) {
        paths = output.createPathProvider(PackOutput.Target.DATA_PACK,"loot_modifiers");
        this.lookup = lookup;
    }
    protected abstract void start();
    protected final void add(Identifier id, ModifierData rule, ICondition... guards) {
        if (id.toString().equals("neoforge:global_loot_modifiers"))
            throw new IllegalArgumentException("Reserved legacy loot index");
        if (entries.putIfAbsent(id,new Entry(Objects.requireNonNull(rule), List.of(guards))) != null)
            throw new IllegalArgumentException("Duplicate loot modifier " + id);
    }
    public String getName() { return "Global Loot Modifiers"; }

    public final CompletableFuture<?> run(CachedOutput sink) {
        return lookup.thenCompose(provider -> {
            registries = provider;
            entries.clear();
            start();
            var tasks = new ArrayList<CompletableFuture<?>>();
            entries.forEach((id,entry) -> {
                var json = entry.rule.json();
                var cache = sink.withConditions(entry.guards);
                if (json.has("entity") && json.has("block")) throw new IllegalArgumentException("Conflicting targets " + id);
                for (String key : List.of("item","replacement"))
                    if (json.has(key)) cache.item(id,key,Identifier.parse(json.get(key).getAsString()));
                tasks.add(DataProvider.saveStable(cache,json,paths.json(id),entry.guards));
            });
            return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
        });
    }
}

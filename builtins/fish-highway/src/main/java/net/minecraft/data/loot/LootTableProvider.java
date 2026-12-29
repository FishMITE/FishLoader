package net.minecraft.data.loot;

import com.mojang.serialization.JsonOps;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.entries.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ConditionalOutput;

/** Strict NeoForge 26.4 LootTableProvider with requiredTables, SubProviderEntry, and ValidationContext. */
public class LootTableProvider implements DataProvider {
    public record SubProviderEntry(Function<HolderLookup.Provider, LootTableSubProvider> provider,
                                   LootContextParamSet paramSet) {}

    private final PackOutput.PathProvider pathProvider;
    private final Set<ResourceKey<LootTable>> requiredTables;
    private final List<SubProviderEntry> subProviders;
    private final CompletableFuture<HolderLookup.Provider> registries;

    public LootTableProvider(PackOutput output, Set<ResourceKey<LootTable>> requiredTables,
                             List<SubProviderEntry> subProviders,
                             CompletableFuture<HolderLookup.Provider> registries) {
        this.pathProvider = output.createPathProvider(PackOutput.Target.DATA_PACK, "loot_table");
        this.requiredTables = Set.copyOf(requiredTables);
        this.subProviders = List.copyOf(subProviders);
        this.registries = Objects.requireNonNull(registries);
    }

    @Override public String getName() { return "Loot Tables"; }

    protected List<SubProviderEntry> getTables() { return subProviders; }

    protected void validate(Map<Identifier, LootTable> map, ValidationContext validationContext) {
        var missing = new LinkedHashSet<>(requiredTables);
        for (var id : map.keySet()) missing.remove(ResourceKey.create(Registries.LOOT_TABLE, id));
        if (!missing.isEmpty()) {
            validationContext.reportProblem("Missing required loot tables: " + missing);
        }
        map.forEach((id, table) -> table.validate(
                validationContext.setContextKeySet(table.getParamSet())
                        .enterElement("{" + id + "}", ResourceKey.create(Registries.LOOT_TABLE, id))));
    }

    @Override
    public final CompletableFuture<?> run(CachedOutput sink) {
        return registries.thenCompose(lookup -> {
            LootRegistries.bootstrap();
            var tables = new TreeMap<Identifier, LootTable>();
            var conditions = new HashMap<Identifier, List<ICondition>>();

            for (var entry : getTables()) {
                var sub = entry.provider().apply(lookup);
                BiConsumer<ResourceKey<LootTable>, LootTable.Builder> collector = (key, builder) -> {
                    var id = key.identifier();
                    if (tables.putIfAbsent(id, builder.setParamSet(entry.paramSet()).build()) != null) {
                        throw new IllegalArgumentException("Duplicate loot table " + id);
                    }
                    conditions.put(id, List.of());
                };
                if (sub instanceof ConditionalAware aware) {
                    aware.generateConditional((key, builder, guards) -> {
                        var id = key.identifier();
                        if (tables.putIfAbsent(id, builder.setParamSet(entry.paramSet()).build()) != null) {
                            throw new IllegalArgumentException("Duplicate loot table " + id);
                        }
                        conditions.put(id, List.copyOf(guards));
                    });
                } else {
                    sub.generate(collector);
                }
            }

            var validation = new ValidationContext(
                    net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ALL_PARAMS,
                    lookup, tables);
            validate(tables, validation);
            if (validation.hasErrors()) {
                throw new IllegalStateException("Loot table validation failed: " + validation.getReport());
            }

            var ops = RegistryOps.forLookup(lookup);
            var writes = new ArrayList<CompletableFuture<?>>();
            tables.forEach((id, table) -> {
                var guards = conditions.getOrDefault(id, List.of());
                var cache = sink.withConditions(guards);
                validateReferences(cache, id, table);
                var json = LootTable.DIRECT_CODEC.encodeStart(ops, table).getOrThrow();
                writes.add(DataProvider.saveStable(cache, json, pathProvider.json(id), guards));
            });
            return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
        });
    }

    private static void validateReferences(CachedOutput cache, Identifier id, LootTable table) {
        for (int i = 0; i < table.getPools().size(); i++) {
            var pool = table.getPools().get(i);
            String prefix = "pools[" + i + "].";
            for (int j = 0; j < pool.getEntries().size(); j++) {
                validateEntry(cache, id, prefix + "entries[" + j + "]", pool.getEntries().get(j));
            }
        }
    }

    private static void validateEntry(CachedOutput cache, Identifier id, String path, LootPoolEntryContainer entry) {
        if (entry instanceof LootItem item) {
            cache.item(id, path + ".name", item.itemId());
        } else if (entry instanceof TagEntry tag) {
            cache.registry(id, path + ".name", "item", tag.tag().identifier(), true, false);
        } else if (entry instanceof NestedLootTable nested) {
            nested.contents().ifRight(inline -> validateReferences(cache, id, inline));
        } else if (entry instanceof CompositeEntryBase composite) {
            var children = composite.getChildren();
            for (int i = 0; i < children.size(); i++) {
                validateEntry(cache, id, path + ".children[" + i + "]", children.get(i));
            }
        }
    }

    /** Optional internal marker implemented by sub-providers carrying per-table IConditions. */
    interface ConditionalAware {
        void generateConditional(ConditionalConsumer output);
    }

    @FunctionalInterface
    interface ConditionalConsumer {
        void accept(ResourceKey<LootTable> key, LootTable.Builder builder, List<ICondition> conditions);
    }
}

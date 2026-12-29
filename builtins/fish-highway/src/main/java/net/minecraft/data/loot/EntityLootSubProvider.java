package net.minecraft.data.loot;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.conditions.ICondition;

/** NeoForge 26.4 EntityLootSubProvider with headless-safe Object/Identifier/ResourceKey helpers. */
public abstract class EntityLootSubProvider implements LootTableSubProvider, LootTableProvider.ConditionalAware {
    protected final HolderLookup.Provider registries;
    private final Map<ResourceKey<LootTable>, Entry> map = new LinkedHashMap<>();

    private record Entry(LootTable.Builder builder, List<ICondition> conditions) {}

    protected EntityLootSubProvider(HolderLookup.Provider registries) {
        this.registries = Objects.requireNonNull(registries);
    }

    protected abstract void generate();

    @Override
    public final void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output) {
        map.clear();
        generate();
        map.forEach((key, entry) -> output.accept(key, entry.builder));
    }

    @Override
    public final void generateConditional(LootTableProvider.ConditionalConsumer output) {
        map.clear();
        generate();
        map.forEach((key, entry) -> output.accept(key, entry.builder, entry.conditions));
    }

    protected static ResourceKey<LootTable> entityTableKey(Object entity) {
        var id = resolveId(entity);
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(id.getNamespace(), "entities/" + id.getPath()));
    }

    protected static Identifier resolveId(Object obj) {
        if (obj instanceof Identifier id) return id;
        if (obj instanceof ResourceKey<?> key) return key.identifier();
        if (obj instanceof net.minecraft.core.Holder<?> holder) return holder.unwrapKey().orElseThrow().identifier();
        if (obj instanceof java.util.function.Supplier<?> sup) return resolveId(sup.get());
        return Runtime.idOf(obj);
    }

    private static final class Runtime {
        static Identifier idOf(Object obj) {
            if (obj instanceof EntityType<?> type) return BuiltInRegistries.ENTITY_TYPE.getKey(type);
            throw new IllegalArgumentException("Unsupported entity reference: " + obj);
        }
    }

    protected final void add(Object entityType, LootTable.Builder table) {
        add(entityType, entityTableKey(entityType), table, new ICondition[0]);
    }

    protected final void add(Object entityType, LootTable.Builder table, ICondition... conditions) {
        add(entityType, entityTableKey(entityType), table, conditions);
    }

    protected final void add(Object entityType, ResourceKey<LootTable> tableKey, LootTable.Builder table, ICondition... conditions) {
        if (map.putIfAbsent(tableKey, new Entry(table, List.of(conditions))) != null) {
            throw new IllegalArgumentException("Duplicate entity loot table " + tableKey);
        }
    }
}

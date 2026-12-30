package net.minecraft.data.loot;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.loot.LootTable;

public abstract class EntityLootSubProvider implements LootTableSubProvider {
    protected final LootTableSubProvider.Context output;
    private final Map<ResourceKey<LootTable>, LootTable.Builder> map = new LinkedHashMap<>();

    protected EntityLootSubProvider(LootTableSubProvider.Context output) {
        this.output = Objects.requireNonNull(output);
    }

    public abstract void generate();

    @Override
    public void run() {
        map.clear();
        generate();
        map.forEach(output::accept);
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
        add(entityType, entityTableKey(entityType), table);
    }

    protected final void add(Object entityType, ResourceKey<LootTable> tableKey, LootTable.Builder table) {
        if (map.putIfAbsent(tableKey, table) != null) {
            throw new IllegalArgumentException("Duplicate entity loot table " + tableKey);
        }
    }
}

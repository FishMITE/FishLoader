package net.minecraft.world;

import net.minecraft.EntityPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

/** Container contract supporting lazy server-side loot table unpacking aligned with NeoForge 26.4. */
public interface RandomizableContainer {
    String LOOT_TABLE_TAG = "LootTable";
    String LOOT_TABLE_SEED_TAG = "LootTableSeed";

    ResourceKey<LootTable> getLootTable();
    void setLootTable(ResourceKey<LootTable> lootTable);

    long getLootTableSeed();
    void setLootTableSeed(long seed);

    default void setLootTable(ResourceKey<LootTable> lootTable, long seed) {
        setLootTable(lootTable);
        setLootTableSeed(seed);
    }

    void unpackLootTable(EntityPlayer player);
}

package net.minecraft.world.level.storage.loot.entries;

import java.util.function.Consumer;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

public interface LootPoolEntry {
    int getWeight(float luck);
    void createItemStack(Consumer<ItemStack> output, LootContext context);
}

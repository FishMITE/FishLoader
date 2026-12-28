package org.moddedmite.fishloader.builtin.highway.game.registry;

import org.moddedmite.fishloader.builtin.highway.game.block.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.block.FireTables;

import net.minecraft.Item;
import net.minecraft.Block;
import net.minecraft.StatBase;
import net.minecraft.StatList;

import java.util.Arrays;

/** Called under the registration write guard, before any factory in the batch runs. */
final class RuntimeTables {
    private RuntimeTables() {}

    // R196 may initialize crafting statistics after the first registration batch.
    private static StatBase[] resize(StatBase[] stats, int size) {
        return stats == null ? null : Arrays.copyOf(stats, size);
    }

    static void ensureBlocks(int required) {
        int size = RuntimeSlots.grow(Block.blocksList.length, required, RuntimeSlots.BLOCK_LIMIT);
        if (size == Block.blocksList.length) return;
        ((BlockInitialization) Block.stone).highway$growBlocks(size);
        ((FireTables) (Object) Block.fire).highway$growFire(size);
        StatList.mineBlockStatArray = resize(StatList.mineBlockStatArray, size);
    }

    static void ensureItems(int required) {
        int size = RuntimeSlots.grow(Item.itemsList.length, required, RuntimeSlots.ITEM_LIMIT);
        if (size == Item.itemsList.length) return;
        Item[] items = Arrays.copyOf(Item.itemsList, size);
        StatBase[] crafted = resize(StatList.objectCraftStats, size);
        StatBase[] used = resize(StatList.objectUseStats, size);
        StatBase[] broken = resize(StatList.objectBreakStats, size);
        StatList.objectCraftStats = crafted;
        StatList.objectUseStats = used;
        StatList.objectBreakStats = broken;
        Item.itemsList = items;
    }
}

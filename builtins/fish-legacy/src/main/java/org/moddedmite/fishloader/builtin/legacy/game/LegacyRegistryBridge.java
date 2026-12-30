package org.moddedmite.fishloader.builtin.legacy.game;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

import java.util.IdentityHashMap;

/** Only import objects with a matching allocator name and final game slot. Textures are not keys. */
public final class LegacyRegistryBridge {
    private static final LegacyBindings<Block> BLOCKS = LegacyBindings.of(Block.class);
    private static final LegacyBindings<Item> ITEMS = LegacyBindings.of(Item.class);
    private static final ThreadLocal<LegacyRegistryBridge> ACTIVE = new ThreadLocal<>();

    private final IdentityHashMap<Block, Identifier> blocks = new IdentityHashMap<>();
    private final IdentityHashMap<Item, Identifier> items = new IdentityHashMap<>();

    private LegacyRegistryBridge() {}

    public static void checkOpen() {
        BLOCKS.checkOpen();
        ITEMS.checkOpen();
    }

    public static void checkTarget(Block block) {
        checkOpen();
        if (BLOCKS.claimed(block.blockID)) throw new IllegalStateException("Highway block slot " + block.blockID);
    }

    public static void checkTarget(Item item) {
        checkOpen();
        if (ITEMS.claimed(item.itemID)) throw new IllegalStateException("Highway item slot " + item.itemID);
    }

    public static void collectEvents(Runnable dispatch) {
        checkOpen();
        if (ACTIVE.get() != null) {
            dispatch.run();
            return;
        }
        var batch = new LegacyRegistryBridge();
        ACTIVE.set(batch);
        try {
            dispatch.run();
            batch.blocks.forEach(LegacyRegistryBridge::bindBlock);
            batch.items.forEach(LegacyRegistryBridge::bindItem);
            BLOCKS.markEventsComplete();
            ITEMS.markEventsComplete();
        } finally {
            ACTIVE.remove();
        }
    }

    // Some event buses replay callbacks after the normal dispatch has completed.
    public static void item(Item item, String ignoredNamespace) {
        if (allocatedKeyOrNull(item) == null && ITEMS.configuredKey(item.itemID) != null) return;
        var batch = ACTIVE.get();
        if (batch == null) bindItem(item, allocatedKey(item));
        else batch.items.put(item, allocatedKey(item));
    }

    public static void itemPath(Item item, String path) {
        var key = allocatedKeyOrNull(item);
        if (key == null) {
            if (ITEMS.configuredKey(item.itemID) != null) return;
            throw missing(item, item.itemID);
        }
        var batch = ACTIVE.get();
        if (batch == null) bindItem(item, key);
        else batch.items.put(item, key);
    }

    public static void block(Block block, String ignoredNamespace) {
        if (allocatedKeyOrNull(block) == null && BLOCKS.configuredKey(block.blockID) != null) return;
        var batch = ACTIVE.get();
        if (batch == null) bindBlock(block, allocatedKey(block));
        else batch.blocks.put(block, allocatedKey(block));
    }

    public static void blockPath(Block block, String path) {
        var key = allocatedKeyOrNull(block);
        if (key == null) {
            if (BLOCKS.configuredKey(block.blockID) != null) return;
            throw missing(block, block.blockID);
        }
        var batch = ACTIVE.get();
        if (batch == null) bindBlock(block, key);
        else batch.blocks.put(block, key);
    }

    public static void blockItem(Block block) {
        var batch = ACTIVE.get();
        if (batch != null && batch.blocks.containsKey(block)) return;
        var key = BLOCKS.modKey(block);
        if (key != null) {
            // A replay may create the form after the block was already published.
            bindBlock(block, key);
            return;
        }
        block(block, "");
    }

    private static Identifier allocatedKey(Block block) {
        var key = allocatedKeyOrNull(block);
        if (key == null) throw missing(block, block.blockID);
        return key;
    }

    private static Identifier allocatedKeyOrNull(Block block) {
        int slot = block.blockID;
        var key = BLOCKS.resolve(slot, ignored -> false);
        return key;
    }

    private static Identifier allocatedKey(Item item) {
        var key = allocatedKeyOrNull(item);
        if (key == null) throw missing(item, item.itemID);
        return key;
    }

    private static Identifier allocatedKeyOrNull(Item item) {
        if (item instanceof ItemBlock form) return allocatedKeyOrNull(form.getBlock());
        int slot = item.itemID;
        var key = ITEMS.resolve(slot, other -> other >= 0 && other < Item.itemsList.length && Item.itemsList[other] != null);
        return key;
    }

    private static IllegalStateException missing(Object value, int slot) {
        return new IllegalStateException("No modern key for legacy registration " + value.getClass().getName()
                + " in slot " + slot + "; add a Highway legacy mapping or use an explicit registry path");
    }

    private static void bindBlock(Block block, Identifier name) {
        int slot = block.blockID;
        if (slot <= 0 || slot >= Block.blocksList.length || Block.blocksList[slot] != block) return;
        BLOCKS.bind(block, name);
        if (slot < Item.itemsList.length && Item.itemsList[slot] instanceof ItemBlock form && form.getBlock() == block && form.itemID == slot) {
            ITEMS.bind(form, name);
        }
    }

    private static void bindItem(Item item, Identifier name) {
        if (item instanceof ItemBlock form) {
            Block block = form.getBlock();
            if (block != null) bindBlock(block, name);
            return;
        }
        int slot = item.itemID;
        if (slot < 0 || slot >= Item.itemsList.length || Item.itemsList[slot] != item) return;
        ITEMS.bind(item, name);
    }

    public static void checkAlias(int slot) {
        checkOpen();
        if (slot < 0 || slot >= Item.itemsList.length) throw new IllegalArgumentException("Invalid item alias " + slot);
        if (ITEMS.claimed(slot) || ITEMS.bound(slot)) throw new IllegalStateException("Item alias would replace registered slot " + slot);
    }
}

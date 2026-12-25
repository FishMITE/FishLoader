package org.moddedmite.fishloader.builtin.legacy.game;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.api.block.IBlock;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

import java.util.IdentityHashMap;

/** Only import objects with a matching allocator name and final game slot. Textures are not keys. */
public final class LegacyRegistryBridge {
    private static final LegacyBindings<Block> BLOCKS = LegacyBindings.of(Block.class);
    private static final LegacyBindings<Item> ITEMS = LegacyBindings.of(Item.class);
    private static final ThreadLocal<LegacyRegistryBridge> ACTIVE = new ThreadLocal<>();

    private final IdentityHashMap<Block, String> blocks = new IdentityHashMap<>();
    private final IdentityHashMap<Item, String> items = new IdentityHashMap<>();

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
    public static void item(Item item, String namespace) {
        var batch = ACTIVE.get();
        if (batch == null) bindItem(item, namespace);
        else batch.items.put(item, namespace);
    }

    public static void block(Block block, String namespace) {
        var batch = ACTIVE.get();
        if (batch == null) bindBlock(block, namespace);
        else batch.blocks.put(block, namespace);
    }

    public static void blockItem(Block block) {
        var legacy = (IBlock) block;
        if (legacy.hasNamespaceSet()) block(block, legacy.getNamespace());
    }

    private static void bindBlock(Block block, String namespace) {
        int slot = block.blockID;
        if (slot <= 0 || slot > 4095 || Block.blocksList[slot] != block) return;
        Identifier name = BLOCKS.resolve(namespace, slot, ignored -> false);
        if (name == null) return;
        BLOCKS.bind(block, name);
        if (Item.itemsList[slot] instanceof ItemBlock form && form.getBlock() == block && form.itemID == slot) {
            ITEMS.bind(form, name);
        }
    }

    private static void bindItem(Item item, String namespace) {
        if (item instanceof ItemBlock form) {
            Block block = form.getBlock();
            if (block != null) bindBlock(block, namespace);
            return;
        }
        int slot = item.itemID;
        if (slot < 0 || slot >= Item.itemsList.length || Item.itemsList[slot] != item) return;
        Identifier name = ITEMS.resolve(namespace, slot,
                other -> other < Item.itemsList.length && Item.itemsList[other] != null);
        if (name != null) ITEMS.bind(item, name);
    }

    public static void checkAlias(int slot) {
        checkOpen();
        if (slot < 0 || slot >= Item.itemsList.length) throw new IllegalArgumentException("Invalid item alias " + slot);
        if (ITEMS.claimed(slot) || ITEMS.bound(slot)) throw new IllegalStateException("Item alias would replace registered slot " + slot);
    }
}

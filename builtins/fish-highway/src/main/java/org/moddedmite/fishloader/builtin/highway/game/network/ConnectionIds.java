package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Entity;
import net.minecraft.EntityEnderman;
import net.minecraft.EntityMinecart;
import net.minecraft.ExtendedBlockStorage;
import net.minecraft.Item;
import net.minecraft.WatchableObject;
import net.xiaoyu233.fml.reload.utils.MultiBlockChanges;

import java.util.List;
import java.util.Map;

/** Only remote clients translate. The server, memory connections and local serialization keep native IDs. */
public final class ConnectionIds {
    static final ConnectionIds IDENTITY = new ConnectionIds(null, null, null, null);
    private final int[] blocks;
    private final int[] items;
    private final int[] outgoingItems;
    private final Map<Integer, Integer> stats;

    ConnectionIds(int[] blocks, int[] items, int[] outgoingItems, Map<Integer, Integer> stats) {
        this.blocks = blocks;
        this.items = items;
        this.outgoingItems = outgoingItems;
        this.stats = stats;
    }

    private static int lookup(int[] table, int slot, String kind) {
        if (table == null) return slot;
        if (slot < 0 || slot >= table.length || table[slot] < 0) {
            throw new IllegalArgumentException("Unmapped " + kind + " slot " + slot);
        }
        return table[slot];
    }

    public int block(int wire) { return lookup(blocks, wire, "server block"); }
    public int item(int wire) { return lookup(items, wire, "server item"); }

    public int outgoingItem(int id) {
        if (outgoingItems == null) return id;
        if (id >= 0 && id < Item.itemsList.length && Item.itemsList[id] != null) id = Item.itemsList[id].itemID;
        return lookup(outgoingItems, id, "client item");
    }

    public int stat(int wire) {
        if (stats == null) return wire;
        Integer id = stats.get(wire);
        if (id == null) throw new IllegalArgumentException("Unmapped server statistic " + wire);
        return id;
    }

    /** Called once after both arrays arrive, before removeInvalidBlocks counts or discards any slots. */
    public void section(ExtendedBlockStorage section) {
        if (blocks == null) return;
        byte[] low = section.getBlockLSBArray();
        var high = section.getBlockMSBArray();
        for (int i = 0; i < low.length; i += 2) {
            int nibbles = high == null ? 0 : high.data[i >> 1] & 255;
            int a = block((low[i] & 255) | (nibbles & 15) << 8);
            int b = block((low[i + 1] & 255) | (nibbles & 240) << 4);
            low[i] = (byte) a;
            low[i + 1] = (byte) b;
            if (high == null && (a | b) > 255) high = section.createBlockMSBArray();
            if (high != null) high.data[i >> 1] = (byte) ((a >>> 8) | (b >>> 8) << 4);
        }
    }

    // Watcher indices are entity-specific. These objects belong to the inbound packet.
    public List<?> metadata(Entity entity, List<?> entries) {
        if (blocks == null || entries == null) return entries;
        for (Object entry : entries) {
            var value = (WatchableObject) entry;
            if (entity instanceof EntityEnderman && value.getDataValueId() == 16) {
                value.setObject((short) block((Short) value.getObject()));
            } else if (entity instanceof EntityMinecart && value.getDataValueId() == 20) {
                int packed = (Integer) value.getObject();
                value.setObject((packed & 0xffff0000) | block(packed & 65535));
            }
        }
        return entries;
    }

    public void changes(byte[] data, int count, int chunkX, int chunkZ, MultiBlockChanges.Update update) {
        MultiBlockChanges.decode(data, count, chunkX, chunkZ,
                (x, y, z, id, meta) -> update.apply(x, y, z, block(id), meta));
    }
}

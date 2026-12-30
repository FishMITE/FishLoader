package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Entity;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import net.minecraft.EntityEnderman;
import net.minecraft.EntityMinecart;
import net.minecraft.ExtendedBlockStorage;
import net.minecraft.Item;
import net.minecraft.WatchableObject;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;

import java.util.List;
import java.util.Map;

/** Only remote clients translate. The server, memory connections and local serialization keep native IDs. */
public final class ConnectionIds {
    static final ConnectionIds IDENTITY = new ConnectionIds(null, null, null, null, null, null);
    private final Map<Integer, Integer> blocks;
    private final boolean promote;
    private final Map<Integer, Integer> items;
    private final Map<Integer, Integer> outgoingItems;
    private final Map<Integer, Integer> stats;
    private final Map<Integer, Integer> entities;
    private final Map<Integer, Integer> outgoingEntities;

    ConnectionIds(Map<Integer, Integer> blocks, Map<Integer, Integer> items, Map<Integer, Integer> outgoingItems, Map<Integer, Integer> stats,
                  Map<Integer, Integer> entities, Map<Integer, Integer> outgoingEntities) {
        this.blocks = blocks;
        promote = blocks != null && blocks.entrySet().stream().anyMatch(e -> e.getKey() < 4096 && e.getValue() >= 4096);
        this.items = items;
        this.outgoingItems = outgoingItems;
        this.stats = stats;
        this.entities = entities;
        this.outgoingEntities = outgoingEntities;
    }

    /** Native slots remain local in R196 even when the connection has a different layout. */
    public net.minecraft.tags.TagNetworkSerialization.NetworkPayload localTags(
            net.minecraft.resources.ResourceKey<?> key, net.minecraft.tags.TagNetworkSerialization.NetworkPayload packet) {
        if (this == IDENTITY) return packet;
        Map<Integer, Integer> slots;
        if (key == net.minecraft.core.registries.Registries.BLOCK) slots = blocks;
        else if (key == net.minecraft.core.registries.Registries.ITEM) slots = items;
        else if (key == net.minecraft.core.registries.Registries.ENTITY_TYPE) slots = entities;
        else return packet;
        var local = new java.util.HashMap<net.minecraft.resources.Identifier, it.unimi.dsi.fastutil.ints.IntList>();
        packet.tags().forEach((tag, ids) -> {
            var mapped = new it.unimi.dsi.fastutil.ints.IntArrayList(ids.size());
            for (int id : ids) {
                Integer value = slots.get(id);
                if (value != null) mapped.add(value.intValue());
            }
            local.put(tag, mapped);
        });
        return new net.minecraft.tags.TagNetworkSerialization.NetworkPayload(local);
    }

    public int block(int wire) { return lookup(blocks, wire, "server block"); }
    public int item(int wire) { return lookup(items, wire, "server item"); }

    public int outgoingItem(int id) {
        if (outgoingItems == null) return id;
        if (id >= 0 && id < Item.itemsList.length && Item.itemsList[id] != null) id = Item.itemsList[id].itemID;
        return lookup(outgoingItems, id, "client item");
    }

    public int stat(int wire) { return lookup(stats, wire, "server statistic"); }
    public int entityType(int wire) { return lookup(entities, wire, "server entity type"); }
    public int outgoingEntityType(int local) { return lookup(outgoingEntities, local, "client entity type"); }

    private static int lookup(Map<Integer, Integer> table, int slot, String kind) {
        if (table == null) return slot;
        Integer id = table.get(slot);
        if (id == null) throw new IllegalArgumentException("Unmapped " + kind + " " + slot);
        return id;
    }

    /** Called once after both arrays arrive, before removeInvalidBlocks counts or discards any slots. */
    public void section(ExtendedBlockStorage section) {
        if (blocks == null) return;
        if (promote) {
            for (int i = 0; i < 4096; i++) {
                if (block(section.getExtBlockID(i & 15, i >>> 8, i >> 4 & 15)) < 4096) continue;
                int[] mapped = new int[4096];
                for (int j = 0; j < mapped.length; j++) {
                    mapped[j] = block(section.getExtBlockID(j & 15, j >>> 8, j >> 4 & 15));
                }
                ((WideSection) (Object) section).highway$load(mapped);
                return;
            }
        }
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
            if (entity.getEntityData().isBlockStateSlot(value.getDataValueId())) {
                if (!(value.getObject() instanceof Integer packed) || packed < 0) throw new IllegalArgumentException("Invalid block state");
                RuntimeStates.get().decode(packed);
            } else if (entity instanceof EntityEnderman && value.getDataValueId() == 16) {
                value.setObject(block((Integer) value.getObject()));
            } else if (entity instanceof EntityMinecart && value.getDataValueId() == 20) {
                int packed = (Integer) value.getObject();
                value.setObject((packed & ~RuntimeSlots.BLOCK_MASK) | block(packed & RuntimeSlots.BLOCK_MASK));
            }
        }
        return entries;
    }
}

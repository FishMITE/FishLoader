package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.ItemBlock;
import net.minecraft.Packet;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** A common name order lets Packet1 carry only the server's slot numbers. No peer-supplied lengths. */
public final class RegistryLayout {
    private static final int MAGIC = 0x46485701;
    private static volatile RegistryLayout local;

    private final byte[] digest;
    private final int[] blocks;
    private final int[] items;
    private final int[] stats;

    private RegistryLayout(MessageDigest hash) {
        var blockIds = new TreeMap<String, Integer>();
        for (var block : BLOCK) blockIds.put(BLOCK.getKey(block).toString(), block.blockID);
        var itemIds = new TreeMap<String, Integer>();
        for (var item : ITEM) {
            String shape = item instanceof ItemBlock form ? "block/" + BLOCK.getKey(form.getBlock()) :
                    item.isDamageable() ? "damageable/" + item.getMaxDamage((net.minecraft.EnumQuality) null) : "item";
            itemIds.put(ITEM.getKey(item) + "|" + shape, item.itemID);
        }
        blocks = table(hash, blockIds);
        items = table(hash, itemIds);
        stats = table(hash, StatSerialization.networkEntries());
        digest = hash.digest();
    }

    private static int[] table(MessageDigest hash, Map<String, Integer> sorted) {
        int[] ids = new int[sorted.size()];
        int i = 0;
        for (var entry : sorted.entrySet()) {
            hash.update(entry.getKey().getBytes(StandardCharsets.UTF_8));
            hash.update((byte) 0);
            ids[i++] = entry.getValue();
        }
        hash.update((byte) 0);
        return ids;
    }

    public static void initialize() {
        try {
            var layout = new RegistryLayout(MessageDigest.getInstance("SHA-256"));
            local = layout;
            RegistryHandshake.of(Packet.class).publish(HexFormat.of().formatHex(layout.digest));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public static RegistryLayout local() {
        var layout = local;
        if (layout == null) throw new IllegalStateException("Network registries are not frozen");
        return layout;
    }

    public int size() {
        return 4 + digest.length + 2 * (blocks.length + items.length) + 4 * stats.length;
    }

    public void write(DataOutput output) throws IOException {
        output.writeInt(MAGIC);
        output.write(digest);
        for (int id : blocks) output.writeShort(id);
        for (int id : items) output.writeShort(id);
        for (int id : stats) output.writeInt(id);
    }

    public ConnectionIds read(DataInput input) throws IOException {
        if (input.readInt() != MAGIC) throw new IOException("Incompatible Fish Highway protocol");
        var peer = new byte[digest.length];
        input.readFully(peer);
        if (!Arrays.equals(peer, digest)) throw new IOException("Fish Highway registry names differ");

        int[] fromBlocks = empty(RuntimeSlots.BLOCK_COUNT);
        fromBlocks[0] = 0;
        int[] fromItems = empty(RuntimeSlots.ITEM_COUNT);
        int[] toItems = empty(RuntimeSlots.ITEM_COUNT);
        boolean changed = false;
        for (int id : blocks) {
            int wire = readSlot(input, fromBlocks, id);
            changed |= id != wire;
        }
        for (int id : items) {
            int wire = readSlot(input, fromItems, id);
            toItems[id] = wire;
            changed |= id != wire;
            if (ITEM.byId(id) instanceof ItemBlock && (wire >= fromBlocks.length || fromBlocks[wire] != id)) {
                throw new IOException("Inconsistent network ItemBlock slot " + wire);
            }
        }
        var fromStats = new HashMap<Integer, Integer>();
        for (int id : stats) {
            int wire = input.readInt();
            if (fromStats.put(wire, id) != null) throw new IOException("Duplicate network statistic " + wire);
            changed |= id != wire;
        }
        return changed ? new ConnectionIds(fromBlocks, fromItems, toItems, fromStats) : ConnectionIds.IDENTITY;
    }

    private static int[] empty(int size) {
        var ids = new int[size];
        Arrays.fill(ids, -1);
        return ids;
    }

    private static int readSlot(DataInput input, int[] mapping, int local) throws IOException {
        int wire = input.readUnsignedShort();
        if (wire >= mapping.length || mapping[wire] != -1) throw new IOException("Invalid network slot " + wire);
        mapping[wire] = local;
        return wire;
    }
}

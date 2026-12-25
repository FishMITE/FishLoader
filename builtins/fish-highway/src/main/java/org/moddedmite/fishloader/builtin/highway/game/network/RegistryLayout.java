package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.EntityLiving;
import net.minecraft.ItemBlock;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.Packet;
import net.minecraft.network.syncher.SynchedEntityData;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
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
import java.util.TreeSet;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** A common name order lets Packet1 carry only the server's slot numbers. No peer-supplied lengths. */
public final class RegistryLayout {
    private static final int MAGIC = 0x46485700 | RegistryHandshake.PROTOCOL;
    private static volatile RegistryLayout local;

    private final byte[] digest;
    private final int[] blocks;
    private final int[] items;
    private final int[] stats;
    private final int[] entities;

    private RegistryLayout(MessageDigest hash) {
        var blockIds = new TreeMap<String, Integer>();
        for (var block : BLOCK) blockIds.put(BLOCK.getKey(block).toString(), block.blockID);
        var itemIds = new TreeMap<String, Integer>();
        for (var item : ITEM) {
            String shape = item instanceof ItemBlock form ? "block/" + BLOCK.getKey(form.getBlock()) :
                    item.isDamageable() ? "damageable/" + item.getMaxDamage((net.minecraft.EnumQuality) null) : "item";
            if (item instanceof ItemMonsterPlacer) shape += "/spawn_egg";
            itemIds.put(ITEM.getKey(item) + "|" + shape, item.itemID);
        }
        blocks = table(hash, blockIds);
        items = table(hash, itemIds);
        stats = table(hash, StatSerialization.networkEntries());
        var entityIds = new TreeMap<String, Integer>();
        var definitions = new TreeSet<String>();
        for (var type : ENTITY_TYPE) {
            String name = ENTITY_TYPE.getKey(type).toString();
            int id = ENTITY_TYPE.getId(type);
            Class<?> clazz = EntityList.getClassFromID(id);
            if (clazz == null) {
                // Builder.build(key) without a game class only defines a registry entry.
                definitions.add(name);
                continue;
            }
            if (id <= 0 || id > Short.MAX_VALUE || EntityList.getEntityID(clazz) != id
                    || Highway.getEntityType(clazz.asSubclass(Entity.class)).orElse(null) != type) {
                throw new IllegalStateException("Invalid EntityList binding " + name + " at " + id);
            }
            String kind = EntitySpawn.handles(clazz) ? "highway"
                    : EntityLiving.class.isAssignableFrom(clazz) ? "mob" : "object";
            if (EntitySpawn.handles(clazz) && net.minecraft.world.entity.SpawnData.class.isAssignableFrom(clazz)) {
                kind += "/data";
            }
            if (type.implementation() != null) kind += SynchedEntityData.networkLayout(type.implementation());
            entityIds.put(name + "|" + kind + (EntityList.entityEggs.containsKey(id) ? "/egg" : ""), id);
        }
        entities = table(hash, entityIds);
        // Block entity updates use names in NBT. Packet132.actionType is a protocol opcode.
        names(hash, definitions);
        names(hash, BLOCK_ENTITY_TYPE.keySet().stream().map(Object::toString).sorted().toList());
        fixedIds(hash, net.minecraft.core.registries.BuiltInRegistries.POTION);
        fixedIds(hash, net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT);
        digest = hash.digest();
    }

    /** Potion and enchantment references remain numeric in R196 packets, so peers must share exact slots. */
    private static <T> void fixedIds(MessageDigest hash, net.minecraft.core.Registry<T> registry) {
        var entries = new TreeSet<String>();
        for (T value : registry) entries.add(registry.getKey(value) + "|" + registry.getId(value));
        names(hash, entries);
    }

    private static int[] table(MessageDigest hash, Map<String, Integer> sorted) {
        names(hash, sorted.keySet());
        return sorted.values().stream().mapToInt(Integer::intValue).toArray();
    }

    private static void names(MessageDigest hash, Iterable<String> sorted) {
        for (String name : sorted) {
            hash.update(name.getBytes(StandardCharsets.UTF_8));
            hash.update((byte) 0);
        }
        hash.update((byte) 0);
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
        return 4 + digest.length + 2 * (blocks.length + items.length + entities.length) + 4 * stats.length;
    }

    public void write(DataOutput output) throws IOException {
        output.writeInt(MAGIC);
        output.write(digest);
        for (int id : blocks) output.writeShort(id);
        for (int id : items) output.writeShort(id);
        for (int id : stats) output.writeInt(id);
        for (int id : entities) output.writeShort(id);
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
        var fromEntities = new HashMap<Integer, Integer>();
        var toEntities = new HashMap<Integer, Integer>();
        for (int id : entities) {
            int wire = input.readUnsignedShort();
            if (wire == 0 || wire > Short.MAX_VALUE || fromEntities.put(wire, id) != null) {
                throw new IOException("Invalid network entity type " + wire);
            }
            toEntities.put(id, wire);
            changed |= wire != id;
        }
        return changed ? new ConnectionIds(fromBlocks, fromItems, toItems, fromStats, fromEntities, toEntities)
                : ConnectionIds.IDENTITY;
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

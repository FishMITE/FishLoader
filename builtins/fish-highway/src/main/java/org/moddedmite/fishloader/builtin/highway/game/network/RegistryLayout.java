package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.Entity;
import net.minecraft.core.component.DataComponents;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import static net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import net.minecraft.world.level.block.state.BlockStateAccess;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.EntityList;
import net.minecraft.EntityLiving;
import net.minecraft.ItemBlock;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemMap;
import net.minecraft.Packet;
import net.minecraft.network.syncher.SynchedEntityData;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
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
    private static final StreamCodec<StreamCodec.IO, Integer> HEADER =
            StreamCodec.ofIO(DataOutput::writeInt, DataInput::readInt);
    private static final StreamCodec<StreamCodec.IO, byte[]> DIGEST = StreamCodec.ofIO((output, bytes) -> {
        if (bytes.length != 32) throw new IOException("Expected SHA-256 registry digest");
        output.write(bytes);
    }, input -> {
        var bytes = new byte[32];
        input.readFully(bytes);
        return bytes;
    });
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
            // The map shape also separates builds using the old short packet-131 field.
            if (item instanceof ItemMap) shape += "/map32";
            if (item instanceof ItemMonsterPlacer) shape += "/spawn_egg";
            itemIds.put(ITEM.getKey(item) + "|" + shape, item.itemID);
        }
        blocks = table(hash, blockIds);
        for (int slot : blocks) {
            var block = BLOCK.byId(slot);
            var definition = StateDefinition.forBlock(block);
            if (definition == null || definition.getProperties().isEmpty()) {
                number(hash, 0);
                continue;
            }
            number(hash, definition.getProperties().size());
            number(hash, definition.getLegacyPropertyCount());
            number(hash, ((BlockStateAccess) block).defaultBlockState().getStateIndex());
            for (var property : definition.getProperties()) describe(hash, property);
            var kept = BlockItemState.properties(block);
            number(hash, kept.size());
            for (var property : kept) text(hash, property.getName());
        }
        items = table(hash, itemIds);
        for (int slot : items) {
            var item = ITEM.byId(slot);
            // Equal subtype-zero values may follow different rules on other subtypes.
            var fixed = new TreeSet<String>();
            if (!(item instanceof ItemMap) && (item.getHasSubtypes() || item instanceof net.minecraft.ItemPotion)) {
                for (var type : DataComponents.VARIANT_COMPONENTS)
                    if (!ModifyDefaultComponentsEvent.inheritsVariant(item, type))
                        fixed.add(DATA_COMPONENT_TYPE.getKey(type).toString());
            }
            number(hash, fixed.size());
            for (var key : fixed) text(hash, key);
            byte[] defaults = ComponentNetwork.defaults(ModifyDefaultComponentsEvent.defaultsFor(item));
            number(hash, defaults.length);
            hash.update(defaults);
        }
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
            if (EntitySpawn.handles(clazz) && org.moddedmite.fishloader.builtin.highway.api.network.SpawnData.class.isAssignableFrom(clazz)) {
                kind += "/data";
            }
            if (type.implementation() != null) kind += SynchedEntityData.networkLayout(type.implementation());
            entityIds.put(name + "|" + kind + (EntityList.entityEggs.containsKey(id) ? "/egg" : ""), id);
        }
        entities = table(hash, entityIds);
        // Block entity updates use names in NBT. Packet132.actionType is a protocol opcode.
        names(hash, definitions);
        names(hash, BLOCK_ENTITY_TYPE.keySet().stream().map(Object::toString).sorted().toList());
        fixedIds(hash, net.minecraft.core.registries.BuiltInRegistries.FLUID);
        for (var fluid : net.minecraft.core.registries.BuiltInRegistries.FLUID) {
            if (fluid instanceof net.minecraft.world.level.material.FlowingFluid flowing) {
                net.neoforged.neoforge.fluids.FluidContact.enable();
                var block = flowing.block();
                if (block.fluid != flowing || BLOCK.getKey(block)==null)
                    throw new IllegalStateException("Invalid liquid block " + block);
                text(hash, "fluid/1/" + BLOCK.getKey(block) + "/" + flowing.settings);
            }
        }
        for (String bucket : net.neoforged.neoforge.transfer.fluid.BucketResourceHandler.layout()) text(hash,bucket);
        tags(hash, net.minecraft.core.registries.BuiltInRegistries.FLUID);
        fixedIds(hash, net.minecraft.core.registries.BuiltInRegistries.POTION);
        fixedIds(hash, net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT);
        fixedIds(hash, net.minecraft.core.registries.BuiltInRegistries.CURSE);
        names(hash, net.minecraft.core.registries.BuiltInRegistries.MATERIAL.keySet().stream().map(Object::toString).sorted().toList());
        names(hash, net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.keySet().stream().map(Object::toString).sorted().toList());
        tags(hash, BLOCK);
        tags(hash, BLOCK_ENTITY_TYPE);
        tags(hash, net.minecraft.core.registries.BuiltInRegistries.CURSE);
        tags(hash, net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT);
        tags(hash, ENTITY_TYPE);
        tags(hash, ITEM);
        tags(hash, net.minecraft.core.registries.BuiltInRegistries.MATERIAL);
        tags(hash, net.minecraft.core.registries.BuiltInRegistries.POTION);
        names(hash, net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_PREDICATE_TYPE.keySet().stream()
                .map(Object::toString).sorted().toList());
        var components = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;
        var synchronizedNames = new TreeSet<String>();
        for (var type : components) {
            if (type.streamCodec() != null) {
                String key = components.getKey(type).toString();
                synchronizedNames.add(type.syncToTracking() ? key + "#tracking" : key);
            }
        }
        number(hash, synchronizedNames.size());
        names(hash, synchronizedNames);
        tags(hash, components);
        if (!CraftingPacks.manifest().isEmpty()) names(hash, CraftingPacks.manifest());
        if (!AdvancementPacks.order().isEmpty()) names(hash, AdvancementPacks.manifest());
        text(hash, "fish-dimensions/2");
        // Custom chunks carry R196 biome slots unchanged. Reject different slot layouts.
        for (int i=0;i<255;i++) {
            var biome = net.minecraft.BiomeGenBase.biomeList[i];
            text(hash, biome == null ? "" : i+"/"+biome.biomeName);
        }
        var menus = net.minecraft.core.registries.BuiltInRegistries.MENU;
        for (var id : new TreeSet<>(menus.keySet()))
            hash.update(("menu/" + id + "/" + menus.getValue(id).extended() + ";").getBytes(StandardCharsets.UTF_8));
        names(hash, org.moddedmite.fishloader.builtin.highway.game.entity.LivingAttributes.layout());
        digest = hash.digest();
    }

    private static <T> void tags(MessageDigest hash, net.minecraft.core.Registry<T> registry) {
        text(hash, registry.key().identifier().toString());
        number(hash, registry.getTagNames().size());
        for (var tag : registry.getTagNames().stream().sorted(java.util.Comparator.comparing(t -> t.identifier())).toList()) {
            text(hash, tag.identifier().toString());
            var members = registry.getTag(tag).orElseThrow();
            number(hash, members.size());
            for (var member : members) text(hash, member.unwrapKey().orElseThrow().identifier().toString());
        }
    }

    /** Potion and enchantment references remain numeric in R196 packets, so peers must share exact slots. */
    private static <T> void fixedIds(MessageDigest hash, net.minecraft.core.Registry<T> registry) {
        var entries = new TreeSet<String>();
        for (T value : registry) entries.add(registry.getKey(value) + "|" + registry.getId(value));
        names(hash, entries);
    }

    private static void number(MessageDigest hash, int value) {
        for (int shift = 24; shift >= 0; shift -= 8) hash.update((byte) (value >>> shift));
    }

    private static void text(MessageDigest hash, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        number(hash, bytes.length);
        hash.update(bytes);
    }

    private static <T extends Comparable<T>> void describe(MessageDigest hash, Property<T> property) {
        text(hash, property.getName());
        text(hash, property.getValueClass().getName());
        if (property instanceof IntegerProperty range) {
            number(hash, -1);
            number(hash, range.getPossibleValues().getFirst());
            number(hash, range.getPossibleValues().getLast());
        } else {
            number(hash, property.getPossibleValues().size());
            for (T value : property.getPossibleValues()) text(hash, property.getName(value));
        }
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

    byte[] digest() { return digest.clone(); }

    public int size() {
        return 4 + digest.length + 2 * entities.length + 4 * (blocks.length + items.length + stats.length);
    }

    public void write(DataOutput output) throws IOException {
        var stream = StreamCodec.IO.writing(output);
        HEADER.encode(stream, MAGIC);
        DIGEST.encode(stream, digest);
        for (int id : blocks) output.writeInt(id);
        for (int id : items) output.writeInt(id);
        for (int id : stats) output.writeInt(id);
        for (int id : entities) output.writeShort(id);
    }

    public ConnectionIds read(DataInput input) throws IOException {
        var stream = StreamCodec.IO.reading(input);
        if (HEADER.decode(stream) != MAGIC) throw new IOException("Incompatible Fish Highway protocol");
        var peer = DIGEST.decode(stream);
        if (!Arrays.equals(peer, digest)) throw new IOException("Fish Highway registry names differ");

        var fromBlocks = new HashMap<Integer, Integer>();
        fromBlocks.put(0, 0);
        var fromItems = new HashMap<Integer, Integer>();
        var toItems = new HashMap<Integer, Integer>();
        boolean changed = false;
        for (int id : blocks) {
            int wire = input.readInt();
            if (wire <= 0 || wire >= RuntimeSlots.BLOCK_LIMIT || fromBlocks.put(wire, id) != null) {
                throw new IOException("Invalid network block " + wire);
            }
            changed |= id != wire;
        }
        // The digest includes the owning block key. Item and block wire slots are independent.
        for (int id : items) {
            int wire = input.readInt();
            if (wire < 0 || wire >= RuntimeSlots.ITEM_LIMIT || fromItems.put(wire, id) != null) {
                throw new IOException("Invalid network item " + wire);
            }
            toItems.put(id, wire);
            changed |= id != wire;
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
}

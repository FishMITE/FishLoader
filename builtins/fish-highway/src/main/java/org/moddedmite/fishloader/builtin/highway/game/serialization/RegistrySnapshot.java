package org.moddedmite.fishloader.builtin.highway.game.serialization;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.OverworldBiomes;
import net.minecraft.Curse;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import net.minecraft.Potion;
import net.minecraft.Enchantment;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.zip.CRC32C;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT;
import static net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT;
import static net.minecraft.core.registries.BuiltInRegistries.CURSE;
import static net.minecraft.core.registries.BuiltInRegistries.MATERIAL;

/** A complete, deterministic list of primary keys. Air and secondary numeric slots have no entries. */
record RegistrySnapshot(List<String> blocks, List<String> items,
                        List<String> entities, List<String> blockEntities,
                        List<String> mobEffects, List<String> enchantments,
                        List<String> curses, List<String> materials) {
    private static final String TABLES = "Registries";
    private static final String CHECKSUM = "RegistryChecksum";

    static RegistrySnapshot capture() {
        return new RegistrySnapshot(keys(BLOCK), keys(ITEM), keys(ENTITY_TYPE), keys(BLOCK_ENTITY_TYPE),
                keys(MOB_EFFECT), keys(NATIVE_ENCHANTMENT), keys(CURSE), keys(MATERIAL));
    }

    RegistrySnapshot retain(RegistrySnapshot saved) {
        return new RegistrySnapshot(union(blocks,saved.blocks),union(items,saved.items),
                union(entities,saved.entities),union(blockEntities,saved.blockEntities),
                mobEffects,enchantments,curses,materials);
    }

    private static List<String> union(List<String> live,List<String> saved) {
        var all = new TreeSet<>(live);
        all.addAll(saved);
        return List.copyOf(all);
    }

    private static List<String> keys(Registry<?> registry) {
        return registry.keySet().stream().map(Identifier::toString).sorted().toList();
    }

    private static String table(Registry<?> registry) {
        return registry.key().identifier().toString();
    }

    void write(NBTTagCompound format) {
        var tables = new NBTTagCompound();
        tables.setTag(table(BLOCK), strings(blocks));
        tables.setTag(table(ITEM), strings(items));
        tables.setTag(table(ENTITY_TYPE), strings(entities));
        tables.setTag(table(BLOCK_ENTITY_TYPE), strings(blockEntities));
        tables.setTag(table(MOB_EFFECT), strings(mobEffects));
        tables.setTag(table(NATIVE_ENCHANTMENT), strings(enchantments));
        tables.setTag(table(CURSE), strings(curses));
        tables.setTag(table(MATERIAL), strings(materials));
        format.setCompoundTag(TABLES, tables);
        format.setInteger(CHECKSUM, checksum(true));
        // R196 stores only a byte per column. Never reinterpret an old slot as another biome.
        var slots = new NBTTagCompound();
        OverworldBiomes.registered().forEach((id, biome) -> slots.setInteger(id.toString(), biome.biomeID));
        if (!slots.getTags().isEmpty()) format.setCompoundTag("OverworldBiomes", slots);
    }

    private static NBTTagList strings(List<String> keys) {
        var list = new NBTTagList();
        for (String key : keys) list.appendTag(new NBTTagString("", key));
        return list;
    }

    static RegistrySnapshot read(NBTTagCompound format) {
        if (format.hasKey("OverworldBiomes")) {
            if (!(format.getTag("OverworldBiomes") instanceof NBTTagCompound slots))
                throw new RegistrySerializationException("Invalid overworld biome slots");
            for (var value : slots.getTags()) {
                if (!(value instanceof NBTTagInt slot))
                    throw new RegistrySerializationException("Invalid overworld biome slot");
                var biome = OverworldBiomes.registered().get(RegistrySerialization.parse(slot.getName()));
                if (biome == null || biome.biomeID != slot.data)
                    throw new MissingRegistryEntryException("Expected overworld biome " + slot.getName() + " in slot " + slot.data);
            }
        }
        boolean extended = format.getInteger("DataVersion") >= 10;
        int expectedTables = extended ? 8 : 6;
        if (!(format.getTag(TABLES) instanceof NBTTagCompound tables) || tables.getTags().size() != expectedTables) {
            throw new RegistrySerializationException("Expected " + (extended ? "eight" : "six")
                    + " registry tables in FishHighway.Registries");
        }
        var snapshot = new RegistrySnapshot(readKeys(tables, BLOCK, RuntimeSlots.BLOCK_LIMIT - 1),
                readKeys(tables, ITEM, RuntimeSlots.ITEM_LIMIT),
                readKeys(tables, ENTITY_TYPE, Integer.MAX_VALUE),
                readKeys(tables, BLOCK_ENTITY_TYPE, Integer.MAX_VALUE),
                readKeys(tables, MOB_EFFECT, Potion.potionTypes.length),
                readKeys(tables, NATIVE_ENCHANTMENT, Enchantment.enchantmentsList.length),
                extended ? readKeys(tables, CURSE, Curse.cursesList.length) : List.of(),
                extended ? readKeys(tables, MATERIAL, Integer.MAX_VALUE) : List.of());
        if (!(format.getTag(CHECKSUM) instanceof NBTTagInt sum) || sum.data != snapshot.checksum(extended)) {
            throw new RegistrySerializationException("FishHighway registry snapshot checksum mismatch");
        }
        return snapshot;
    }

    private static List<String> readKeys(NBTTagCompound tables, Registry<?> registry, int limit) {
        String table = table(registry);
        if (!(tables.getTag(table) instanceof NBTTagList list) || list.tagCount() == 0 || list.tagCount() > limit) {
            throw new RegistrySerializationException("Missing or invalid registry snapshot for " + table);
        }
        var names = new TreeSet<String>();
        for (int i = 0; i < list.tagCount(); i++) {
            if (!(list.tagAt(i) instanceof NBTTagString entry) || !names.add(entry.data)) {
                throw new RegistrySerializationException("Invalid or duplicate " + table + " entry at index " + i);
            }
            try {
                RegistrySerialization.parse(entry.data);
            } catch (MissingRegistryEntryException invalid) {
                throw new RegistrySerializationException("Invalid " + table + " key at index " + i + ": " + entry.data, invalid);
            }
        }
        return List.copyOf(names);
    }

    List<WorldPreview.Missing> missingFrom(RegistrySnapshot current) {
        var missing = new ArrayList<WorldPreview.Missing>();
        collectMissing(missing, table(BLOCK), blocks, current.blocks);
        collectMissing(missing, table(ITEM), items, current.items);
        collectMissing(missing, table(ENTITY_TYPE), entities, current.entities);
        collectMissing(missing, table(BLOCK_ENTITY_TYPE), blockEntities, current.blockEntities);
        collectMissing(missing, table(MOB_EFFECT), mobEffects.stream()
                .map(name -> MOB_EFFECT.resolve(Identifier.parse(name)).toString()).toList(), current.mobEffects);
        collectMissing(missing, table(NATIVE_ENCHANTMENT), enchantments, current.enchantments);
        collectMissing(missing, table(CURSE), curses, current.curses);
        collectMissing(missing, table(MATERIAL), materials, current.materials);
        return List.copyOf(missing);
    }

    private static void collectMissing(List<WorldPreview.Missing> missing, String table, List<String> saved, List<String> live) {
        var removed = new TreeSet<>(saved);
        removed.removeAll(live);
        var groups = new java.util.TreeMap<String, List<String>>();
        for (String key : removed)
            groups.computeIfAbsent(key.substring(0, key.indexOf(':')), ignored -> new ArrayList<>()).add(key);
        groups.forEach((namespace, keys) -> missing.add(new WorldPreview.Missing(table, namespace, List.copyOf(keys))));
    }

    // Delimit each canonical ASCII name and each table so moving a key across tables changes the checksum.
    private int checksum(boolean extended) {
        var crc = new CRC32C();
        var groups = extended
                ? List.of(blocks, items, entities, blockEntities, mobEffects, enchantments, curses, materials)
                : List.of(blocks, items, entities, blockEntities, mobEffects, enchantments);
        for (var keys : groups) {
            for (String name : keys) {
                crc.update(name.getBytes(StandardCharsets.UTF_8));
                crc.update(0);
            }
            crc.update(0);
        }
        return (int) crc.getValue();
    }
}

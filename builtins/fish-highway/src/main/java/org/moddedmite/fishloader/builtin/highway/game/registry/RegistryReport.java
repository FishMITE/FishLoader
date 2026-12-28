package org.moddedmite.fishloader.builtin.highway.game.registry;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.entity.LegacyEntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.entity.VanillaEntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayTags;

import org.moddedmite.fishloader.builtin.highway.api.diagnostics.HighwayDebug;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.TileEntity;
import net.minecraft.Potion;
import net.minecraft.Enchantment;
import net.minecraft.Curse;
import net.minecraft.Material;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.EntityListAccessor;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.TileEntityAccessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToIntFunction;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;
import static net.minecraft.core.registries.BuiltInRegistries.POTION;
import static net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT;
import static net.minecraft.core.registries.BuiltInRegistries.CURSE;
import static net.minecraft.core.registries.BuiltInRegistries.MATERIAL;

/** Validate live game mappings before sealing the registries. Reports never supply runtime IDs. */
final class RegistryReport {
    private static final System.Logger LOGGER = System.getLogger("fish-highway");
    private final Map<String, JsonObject> unresolved = new TreeMap<>();
    private final Map<String, JsonObject> aliases = new TreeMap<>();

    private final Map<Object, Class<?>> bindings = new IdentityHashMap<>();

    private RegistryReport() {}

    static RegistryReport validate() {
        var report = new RegistryReport();
        report.check("block", BLOCK, Block.blocksList, block -> block.blockID);
        report.check("item", ITEM, Item.itemsList, item -> item.itemID);
        report.check("potion", POTION, Potion.potionTypes, Potion::getId);
        report.check("enchantment", ENCHANTMENT, Enchantment.enchantmentsList, enchantment -> enchantment.effectId);
        report.check("curse", CURSE, Curse.cursesList, curse -> curse.id);
        report.checkMaterials();
        for (Block block : BLOCK) {
            int slot = block.blockID;
            if (ConstructionContext.isBlockOnly(slot)) {
                if (Highway.getBlockItem(block).isPresent()) {
                    throw new IllegalStateException("Unexpected item in block-only slot " + slot);
                }
                continue;
            }
            if (ConstructionContext.claimed(slot) && (!(ITEM.byId(ConstructionContext.formId(block)) instanceof ItemBlock form)
                    || form.getBlock() != block || !BLOCK.getKey(block).equals(ITEM.getKey(form)))) {
                throw new IllegalStateException("Missing or mismatched ItemBlock for " + BLOCK.getKey(block)
                        + " in slot " + slot);
            }
        }
        for (Item item : ITEM) {
            if (item instanceof ItemBlock form && (form.getBlock() == null
                    || ConstructionContext.formId(form.getBlock()) != item.itemID)) {
                throw new IllegalStateException("Mismatched block for " + ITEM.getKey(item) + " in slot " + item.itemID);
            }
        }
        report.checkTypes();
        return report;
    }

    private void checkTypes() {
        VanillaEntityBindings.collectBindings(bindings);
        LegacyEntityBindings.collectBindings(bindings);
        EntityBindings.collectBindings(bindings);
        for (var type : ENTITY_TYPE) {
            var clazz = bindings.get(type);
            int id = ENTITY_TYPE.getId(type);
            if (clazz == null && type.implementation() == null) continue; // Registry-only definition
            if (clazz == null || EntityList.getClassFromID(id) != clazz || EntityList.getEntityID(clazz) != id
                    || EntityBindings.entity(clazz.asSubclass(Entity.class)) != type) {
                throw new IllegalStateException("Inconsistent entity " + type.key() + " at slot " + id + " for " + clazz);
            }
            checkName(type.key().identifier().toString(), clazz, type.implementation(),
                    EntityListAccessor.classes(), EntityListAccessor.names());
        }
        for (var type : BLOCK_ENTITY_TYPE) {
            var clazz = bindings.get(type);
            if (clazz == null && type.implementation() == null) continue;
            if (clazz == null || EntityBindings.blockEntity(clazz.asSubclass(TileEntity.class)) != type) {
                throw new IllegalStateException("Inconsistent block entity " + type.key() + " for " + clazz);
            }
            checkName(type.key().identifier().toString(), clazz, type.implementation(),
                    TileEntityAccessor.classes(), TileEntityAccessor.names());
            for (var block : type.getValidBlocks()) {
                if (BLOCK.getKey(block) == null || EntityBindings.blockEntity(block) != type) {
                    throw new IllegalStateException("Inconsistent block " + BLOCK.getKey(block) + " for " + type.key());
                }
            }
        }
    }

    private static void checkName(String key, Class<?> clazz, Class<?> implementation,
                                  Map<Class<?>, String> classes, Map<String, Class<?>> names) {
        String name = classes.get(clazz);
        if (name == null || names.get(name) != clazz
                || (implementation != null && (implementation != clazz || !key.equals(name)))) {
            throw new IllegalStateException("Inconsistent MITE name " + name + " for " + key + " (" + clazz.getName() + ")");
        }
    }

    private void checkMaterials() {
        for (Material material : MATERIAL) {
            int slot = MATERIAL.getId(material);
            var name = MATERIAL.getKey(material);
            if (slot < 0 || slot >= Material.num_materials || Material.materials[slot] != material
                    || MATERIAL.byId(slot) != material || name == null || MATERIAL.getValue(name) != material) {
                throw new IllegalStateException("Inconsistent material " + name + " in slot " + slot);
            }
        }
        for (int slot = 0; slot < Material.num_materials; slot++) {
            Material value = Material.materials[slot];
            if (value == null) continue;
            if (MATERIAL.getKey(value) == null) {
                unresolved.put("material/" + slot, describe(value, slot));
            }
        }
    }

    private <T> void check(String type, Registry<T> registry, T[] slots, ToIntFunction<T> id) {
        for (T value : registry) {
            int slot = registry.getId(value);
            var name = registry.getKey(value);
            if (slot < 0 || slot >= slots.length || slots[slot] != value || id.applyAsInt(value) != slot
                    || registry.byId(slot) != value || name == null || registry.getValue(name) != value) {
                throw new IllegalStateException("Inconsistent " + type + " " + name + " in slot " + slot);
            }
        }
        for (int slot = 0; slot < slots.length; slot++) {
            T value = slots[slot];
            if (value == null) continue;
            int canonical = id.applyAsInt(value);
            if (canonical != slot) {
                aliases.put(type + "/" + slot, describe(value, canonical));
            } else if (registry.getKey(value) == null) {
                unresolved.put(type + "/" + slot, describe(value, slot));
            }
        }
    }

    private static JsonObject describe(Object value, int id) {
        var entry = new JsonObject();
        entry.addProperty("runtimeId", id);
        entry.addProperty("class", value.getClass().getName());
        return entry;
    }

    private static <T> Map<String, JsonObject> entries(Registry<T> registry) {
        var result = new TreeMap<String, JsonObject>();
        for (T value : registry) {
            result.put(registry.getKey(value).toString(), describe(value, registry.getId(value)));
        }
        return result;
    }

    private <T> Map<String, JsonObject> types(Registry<T> registry, Map<Class<?>, String> names) {
        var result = new TreeMap<String, JsonObject>();
        for (T type : registry) {
            var entry = new JsonObject();
            entry.addProperty("runtimeId", registry.getId(type));
            var clazz = bindings.get(type);
            if (clazz != null) {
                entry.addProperty("class", clazz.getName());
                entry.addProperty("miteName", names.get(clazz));
            } else {
                entry.addProperty("registryOnly", true);
            }
            if (type instanceof BlockEntityType<?> tile && clazz != null) {
                var blocks = new JsonArray();
                tile.getValidBlocks().stream().map(BLOCK::getKey).map(Object::toString).sorted().forEach(blocks::add);
                entry.add("validBlocks", blocks);
            }
            result.put(registry.getKey(type).toString(), entry);
        }
        return result;
    }

    void publish(HighwayTags.Startup tags) {
        if (!unresolved.isEmpty()) {
            LOGGER.log(System.Logger.Level.WARNING, "Keeping " + unresolved.size()
                    + " numeric-only slots without registry keys: " + unresolved.keySet().stream().limit(10).toList()
                    + ". Use -Dfish.debug.highway=registries for the full report.");
        }
        if (!HighwayDebug.REGISTRIES.enabled()) return;
        try {
            var dir = Files.createDirectories(Path.of(System.getProperty("user.dir"), "debug", "registries"));
            var gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(dir.resolve("tags.json"), gson.toJson(tags.report()));
            Files.writeString(dir.resolve("block.json"), gson.toJson(entries(BLOCK)));
            Files.writeString(dir.resolve("item.json"), gson.toJson(entries(ITEM)));
            Files.writeString(dir.resolve("entity_type.json"), gson.toJson(types(ENTITY_TYPE, EntityListAccessor.classes())));
            Files.writeString(dir.resolve("block_entity_type.json"), gson.toJson(types(BLOCK_ENTITY_TYPE, TileEntityAccessor.classes())));
            Files.writeString(dir.resolve("fluid.json"), gson.toJson(entries(net.minecraft.core.registries.BuiltInRegistries.FLUID)));
            Files.writeString(dir.resolve("potion.json"), gson.toJson(entries(POTION)));
            Files.writeString(dir.resolve("enchantment.json"), gson.toJson(entries(ENCHANTMENT)));
            Files.writeString(dir.resolve("curse.json"), gson.toJson(entries(CURSE)));
            Files.writeString(dir.resolve("material.json"), gson.toJson(entries(MATERIAL)));
            Files.writeString(dir.resolve("unresolved.json"), gson.toJson(unresolved));
            Files.writeString(dir.resolve("aliases.json"), gson.toJson(aliases));
        } catch (IOException | RuntimeException error) {
            LOGGER.log(System.Logger.Level.WARNING, "Failed to write registry diagnostics", error);
        }
    }
}

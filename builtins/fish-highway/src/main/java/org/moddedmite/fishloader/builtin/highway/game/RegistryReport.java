package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.core.Registry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToIntFunction;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Validate the live arrays before sealing either registry. Reports never supply runtime IDs. */
final class RegistryReport {
    private static final System.Logger LOGGER = System.getLogger("fish-highway");
    private final Map<String, JsonObject> unresolved = new TreeMap<>();
    private final Map<String, JsonObject> aliases = new TreeMap<>();

    private RegistryReport() {}

    static RegistryReport validate() {
        var report = new RegistryReport();
        report.check("block", BLOCK, Block.blocksList, block -> block.blockID);
        report.check("item", ITEM, Item.itemsList, item -> item.itemID);
        for (Block block : BLOCK) {
            int slot = block.blockID;
            if (ConstructionContext.claimed(slot) && (!(ITEM.byId(slot) instanceof ItemBlock form)
                    || form.getBlock() != block || !BLOCK.getKey(block).equals(ITEM.getKey(form)))) {
                throw new IllegalStateException("Missing or mismatched ItemBlock for " + BLOCK.getKey(block)
                        + " in slot " + slot);
            }
        }
        for (Item item : ITEM) {
            if (item instanceof ItemBlock form && (item.itemID >= Block.blocksList.length
                    || Block.blocksList[item.itemID] == null || form.getBlock() != Block.blocksList[item.itemID])) {
                throw new IllegalStateException("Mismatched block for " + ITEM.getKey(item) + " in slot " + item.itemID);
            }
        }
        return report;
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

    void publish() {
        if (!unresolved.isEmpty()) {
            LOGGER.log(System.Logger.Level.WARNING, "Keeping " + unresolved.size()
                    + " numeric-only slots without registry keys: " + unresolved.keySet().stream().limit(10).toList()
                    + ". Use -Dfish.debug.dumpRegistries=true for the full report.");
        }
        if (!Boolean.getBoolean("fish.debug.dumpRegistries")) return;
        try {
            var dir = Files.createDirectories(Path.of(System.getProperty("user.dir"), "debug", "registries"));
            var gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(dir.resolve("block.json"), gson.toJson(entries(BLOCK)));
            Files.writeString(dir.resolve("item.json"), gson.toJson(entries(ITEM)));
            Files.writeString(dir.resolve("unresolved.json"), gson.toJson(unresolved));
            Files.writeString(dir.resolve("aliases.json"), gson.toJson(aliases));
        } catch (IOException | RuntimeException error) {
            LOGGER.log(System.Logger.Level.WARNING, "Failed to write registry diagnostics", error);
        }
    }
}

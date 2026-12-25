package org.moddedmite.fishloader.builtin.legacy.game;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.config.ModConfig;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/** Supply identifiers for fixed legacy slots before modern allocation begins. */
public final class LegacyMappings {
    private LegacyMappings() {}

    public static void reserveBlocks() {
        reserve(Block.class, "blocks", 4096, slot -> slot < Block.blocksList.length ? Block.blocksList[slot] : null,
                block -> block.blockID);
    }

    public static void reserveItems() {
        reserve(Item.class, "items", 32000, slot -> slot < Item.itemsList.length ? Item.itemsList[slot] : null,
                item -> item.itemID);
    }

    private static <T> void reserve(Class<T> type, String table, int limit, IntFunction<T> lookup, ToIntFunction<T> id) {
        Path file = ModConfig.DIRECTORY.resolve("fish-highway/legacy-" + table + ".json");
        if (Files.notExists(file)) return;
        var bindings = LegacyBindings.of(type);
        var names = new HashSet<Identifier>();
        try (var reader = new JsonReader(Files.newBufferedReader(file))) {
            reader.setStrictness(Strictness.STRICT);
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                int slot = Integer.parseInt(key);
                if (slot <= 0 || slot >= limit || !Integer.toString(slot).equals(key)
                        || reader.peek() != JsonToken.STRING) {
                    throw new IllegalArgumentException("Expected a primary slot and string key at " + key);
                }
                String text = reader.nextString();
                var name = Identifier.parse(text);
                if (!text.equals(name.toString()) || name.getPath().isEmpty() || !names.add(name)) {
                    throw new IllegalArgumentException("Invalid or duplicate name " + text);
                }
                bindings.configure(slot, name, () -> resolve(file, slot, name, lookup.apply(slot), id));
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing data");
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("Invalid " + file + ": " + error.getMessage(), error);
        }
    }

    private static <T> T resolve(Path file, int slot, Identifier name, T value, ToIntFunction<T> id) {
        if (value == null || id.applyAsInt(value) != slot) {
            throw new IllegalStateException(file + ": missing or aliased slot " + slot + " for " + name);
        }
        if (LegacyNamespaceBridge.isSet(value)
                && !name.getNamespace().equalsIgnoreCase(LegacyNamespaceBridge.get(value))) {
            throw new IllegalStateException(file + ": namespace mismatch at slot " + slot + " for " + name);
        }
        return value;
    }
}

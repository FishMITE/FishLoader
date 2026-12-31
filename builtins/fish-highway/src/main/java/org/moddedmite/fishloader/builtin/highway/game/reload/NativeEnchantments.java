package org.moddedmite.fishloader.builtin.highway.game.reload;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Lowest-priority definitions derived once from the frozen R196 slots. */
final class NativeEnchantments {
    static final Map<Identifier, JsonObject> DEFAULTS = defaults();

    private static Map<Identifier, JsonObject> defaults() {
        var result = new TreeMap<Identifier, JsonObject>();
        var slots = BuiltInRegistries.NATIVE_ENCHANTMENT;
        for (var enchantment : slots) {
            var json = new JsonObject();
            var name = new JsonObject();
            name.addProperty("translate", enchantment.getName());
            json.add("description", name);
            var items = new com.google.gson.JsonArray();
            for (var item : BuiltInRegistries.ITEM)
                if (enchantment.canEnchantItem(item)) items.add(BuiltInRegistries.ITEM.getKey(item).toString());
            json.add("supported_items", items);
            var conflicts = new com.google.gson.JsonArray();
            for (var other : slots)
                if (other != enchantment && !enchantment.canApplyTogether(other))
                    conflicts.add(slots.getKey(other).toString());
            json.add("exclusive_set", conflicts);
            int levels = enchantment.hasLevels() ? enchantment.getNumLevels() : 1;
            int base = enchantment.hasLevels() ? enchantment.getMinEnchantmentLevelsCost(1)
                    : enchantment.getMinEnchantmentLevelsCost();
            json.addProperty("weight", Math.clamp(enchantment.getWeight(), 1, 1024));
            json.addProperty("max_level", Math.clamp(levels, 1, 255));
            json.add("min_cost", cost(base, levels > 1 ? enchantment.getMinEnchantmentLevelsCost(2) - base : 0));
            json.add("max_cost", cost(Integer.MAX_VALUE, 0));
            json.addProperty("anvil_cost", 0);
            var groups = new com.google.gson.JsonArray();
            groups.add("any");
            json.add("slots", groups);
            result.put(slots.getKey(enchantment), json);
        }
        return result;
    }

    private static JsonObject cost(int base, int step) {
        var json = new JsonObject();
        json.addProperty("base", base);
        json.addProperty("per_level_above_first", step);
        return json;
    }
}

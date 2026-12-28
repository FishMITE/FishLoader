package net.minecraft.world.item.enchantment;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public final class EnchantmentHelper {
    private EnchantmentHelper() {}

    public static ItemEnchantments getDataEnchantments(ItemStack stack, boolean stored) {
        return ((MutableDataComponentHolder) stack).getOrDefault(
                stored ? ItemEnchantments.STORED_ENCHANTMENTS : ItemEnchantments.ENCHANTMENTS, ItemEnchantments.EMPTY);
    }

    public static void setDataEnchantments(ItemStack stack, boolean stored, ItemEnchantments levels) {
        var holder = (MutableDataComponentHolder) stack;
        var type = stored ? ItemEnchantments.STORED_ENCHANTMENTS : ItemEnchantments.ENCHANTMENTS;
        if (levels.levels().isEmpty()) holder.remove(type);
        else holder.set(type, levels);
    }

    /** Effective levels exclude stored books and unresolved definitions. Never rewrite raw levels on lookup. */
    public static int getLevel(HolderLookup.Provider lookup, ItemStack stack, Identifier id) {
        var legacy = BuiltInRegistries.ENCHANTMENT.getValue(id);
        if (legacy != null) return ((IItemStackExtension) (Object) stack).getEnchantmentLevel(legacy);
        var def = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).map(r -> r.getValue(id)).orElse(null);
        return def == null ? 0 : Math.min(def.maxLevel(), getDataEnchantments(stack, false).level(id));
    }

    public static Map<Identifier, Integer> getAllLevels(HolderLookup.Provider lookup, ItemStack stack) {
        var levels = new TreeMap<Identifier, Integer>();
        ((IItemStackExtension) (Object) stack).getAllEnchantments().forEach((legacy, level) -> {
            var key = BuiltInRegistries.ENCHANTMENT.getKey(legacy);
            if (key != null) levels.put(key, level);
        });
        lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).ifPresent(registry ->
                getDataEnchantments(stack, false).levels().forEach((id, level) -> {
                    var def = registry.getValue(id);
                    if (def != null) levels.put(id, Math.min(level, def.maxLevel()));
                }));
        return Collections.unmodifiableMap(levels);
    }

    public static HolderLookup.Provider registries() {
        return org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.currentRegistries();
    }

    public static boolean compatible(HolderLookup.Provider lookup, Identifier first, Identifier second) {
        if (first.equals(second)) return false;
        var legacy = BuiltInRegistries.ENCHANTMENT;
        var a = legacy.getValue(first);
        var b = legacy.getValue(second);
        if (a != null && b != null) return a.canApplyTogether(b) && b.canApplyTogether(a);
        var definitions = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
        if (definitions == null) return false;
        var x = definitions.getValue(first);
        var y = definitions.getValue(second);
        if (a == null && x == null || b == null && y == null) return false;
        return (x == null || !x.exclusiveSet().contains(b == null ? definitions : legacy, second))
                && (y == null || !y.exclusiveSet().contains(a == null ? definitions : legacy, first));
    }

    public static boolean supports(EnchantmentDefinition definition, ItemStack stack, boolean table) {
        var items = BuiltInRegistries.ITEM;
        var id = items.getKey(stack.getItem());
        return id != null && definition.supportedItems().contains(items, id)
                && (!table || definition.primaryItems().orElse(definition.supportedItems()).contains(items, id));
    }

    /** Validated upgrades preserve unresolved component entries. Raw setters remain available for migration. */
    public static boolean apply(HolderLookup.Provider lookup, ItemStack stack, Identifier id, int level) {
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
        if (registry == null || stack.stackSize < 1) return false;
        var def = registry.getValue(id);
        boolean book = stack.getItem() == Item.enchantedBook;
        if (def == null || level < 1 || level > def.maxLevel() || !book && !supports(def, stack, false)) return false;
        var existing = getDataEnchantments(stack, book);
        if (existing.level(id) >= level || existing.level(id) == 0 && existing.levels().size() >= ItemEnchantments.LIMIT)
            return false;
        for (var other : existing.levels().keySet())
            if (!id.equals(other) && registry.containsKey(other) && !compatible(lookup, id, other)) return false;
        var tags = book ? stack.getStoredEnchantmentTagList() : stack.getEnchantmentTagList();
        if (tags != null) {
            for (var key : net.minecraft.EnchantmentHelper.getEnchantmentsMapFromTags(tags).keySet()) {
                var other = BuiltInRegistries.ENCHANTMENT.byId((Integer) key);
                if (other != null && !compatible(lookup, id, BuiltInRegistries.ENCHANTMENT.getKey(other))) return false;
            }
        }
        setDataEnchantments(stack, book, existing.with(id, level));
        return true;
    }

    /** Merge a stored book without consuming either input. A failed merge has no output. */
    public static ItemStack mergeBook(HolderLookup.Provider lookup, ItemStack left, ItemStack right, ItemStack nativeOutput) {
        if (left == null || left.stackSize != 1 || right == null || right.getItem() != Item.enchantedBook) return nativeOutput;
        var stored = getDataEnchantments(right, true);
        if (stored.levels().isEmpty()) return nativeOutput;
        // Do not silently discard native entries on a mixed book when the native merge was rejected.
        if (nativeOutput == null && right.getStoredEnchantmentTagList() != null
                && right.getStoredEnchantmentTagList().tagCount() > 0) return null;
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
        if (registry == null) return null;
        var output = (nativeOutput == null ? left : nativeOutput).copy();
        boolean changed = false;
        for (var entry : stored.levels().entrySet()) {
            var id = entry.getKey();
            var definition = registry.getValue(id);
            if (definition == null) return null;
            int old = getDataEnchantments(output, output.getItem() == Item.enchantedBook).level(id);
            int next = Math.min(definition.maxLevel(), entry.getValue() + (entry.getValue() == old ? 1 : 0));
            if (old >= next) continue;
            if (!apply(lookup, output, id, next)) return null;
            changed = true;
        }
        return changed ? output : nativeOutput;
    }

    /** Choose one data entry against the combined weight of eligible native entries.
     * A native win delegates the entire multi-roll operation to MITE. */
    public static ItemStack rollTable(HolderLookup.Provider lookup, ItemStack input, int power, java.util.Random random) {
        var definitions = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
        if (definitions == null || definitions.size() == 0 || input.stackSize != 1
                || !getDataEnchantments(input, false).levels().isEmpty()) return null;
        boolean book = input.getItem() == Item.book;
        var choices = new TreeMap<Identifier, Integer>();
        long total = 0;
        for (var id : definitions.keySet()) {
            var def = definitions.getValueOrThrow(id);
            if (def.levelForCost(power) == 0 || !book && !supports(def, input, true)) continue;
            choices.put(id, def.effectiveWeight());
            total += def.effectiveWeight();
        }
        if (choices.isEmpty()) return null;
        for (var legacy : BuiltInRegistries.ENCHANTMENT) {
            if (!book && !((net.neoforged.neoforge.common.extensions.IEnchantmentExtension) legacy).canApplyAtEnchantingTable(input))
                continue;
            int min = legacy.hasLevels() ? legacy.getMinEnchantmentLevelsCost(1) : legacy.getMinEnchantmentLevelsCost();
            if (power >= min) total += Math.max(0, legacy.getWeight());
        }
        long roll = random.nextLong(total);
        for (var choice : choices.entrySet()) {
            roll -= choice.getValue();
            if (roll >= 0) continue;
            var result = input.copy();
            if (book) result.itemID = Item.enchantedBook.itemID;
            var id = choice.getKey();
            return apply(lookup, result, id, definitions.getValueOrThrow(id).levelForCost(power)) ? result : null;
        }
        return null;
    }
}

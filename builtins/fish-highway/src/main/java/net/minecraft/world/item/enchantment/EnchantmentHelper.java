package net.minecraft.world.item.enchantment;

import net.minecraft.core.component.DataComponents;
import net.minecraft.Item;
import net.minecraft.Enchantment;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemInstance;
import java.util.function.Consumer;
import net.neoforged.neoforge.common.extensions.IItemExtension;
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

    public static int getTagEnchantmentLevel(Holder<Enchantment> enchantment, ItemInstance piece) {
        ItemEnchantments enchantments = piece.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        return enchantments.getLevel(enchantment);
    }

    public static ItemEnchantments updateEnchantments(ItemStack itemStack, Consumer<ItemEnchantments.Mutable> consumer) {
        DataComponentType<ItemEnchantments> componentType = getComponentType(itemStack);
        ItemEnchantments oldEnchantments = itemStack.get(componentType);
        if (oldEnchantments == null) {
            return ItemEnchantments.EMPTY;
        }

        ItemEnchantments.Mutable mutableEnchantments = new ItemEnchantments.Mutable(oldEnchantments);
        consumer.accept(mutableEnchantments);
        ItemEnchantments newEnchantments = mutableEnchantments.toImmutable();
        itemStack.set(componentType, newEnchantments);
        return newEnchantments;
    }

    public static boolean canStoreEnchantments(ItemStack itemStack) {
        return itemStack.has(getComponentType(itemStack));
    }

    public static void setEnchantments(ItemStack itemStack, ItemEnchantments enchantments) {
        itemStack.set(getComponentType(itemStack), enchantments);
    }

    public static ItemEnchantments getEnchantmentsForCrafting(ItemStack itemStack) {
        return itemStack.getOrDefault(getComponentType(itemStack), ItemEnchantments.EMPTY);
    }

    public static DataComponentType<ItemEnchantments> getComponentType(ItemStack itemStack) {
        return itemStack.is(Item.enchantedBook) ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
    }

    public static boolean hasAnyEnchantments(ItemStack itemStack) {
        return !itemStack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()
            || !itemStack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty();
    }

    public static int enchantability(ItemStack stack) {
        if (!stack.has(DataComponents.MAX_STACK_SIZE)) return stack.getItem().getItemEnchantability();
        return stack.getOrDefault(DataComponents.ENCHANTABLE, 0);
    }

    /** R196 gives half credit above the first band and quarter credit above the second. */
    public static int adjustedPower(int power, ItemStack stack) {
        int value = enchantability(stack);
        if (value <= 0) return 0;
        if (power <= value) return power;
        int excess = power - value;
        return Math.round(value + Math.min(excess, value) * 0.5F
                + Math.clamp(excess - value, 0, value) * 0.25F);
    }

    public static ItemEnchantments getDataEnchantments(ItemStack stack, boolean stored) {
        return ((MutableDataComponentHolder) stack).getOrDefault(
                stored ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
    }

    /** Native entries already participate in the R196 table, anvil and tooltip paths. */
    public static ItemEnchantments definitionEntries(ItemStack stack, boolean stored) {
        var all = getDataEnchantments(stack, stored);
        if (all.levels().isEmpty()) return all;
        var result = new TreeMap<>(all.levels());
        result.keySet().removeIf(id -> BuiltInRegistries.ENCHANTMENT.getValue(id) != null);
        return result.size() == all.levels().size() ? all : new ItemEnchantments(result);
    }

    public static void setDataEnchantments(ItemStack stack, boolean stored, ItemEnchantments levels) {
        var holder = (MutableDataComponentHolder) stack;
        var type = stored ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        if (stored && levels.isEmpty() && !stack.is(Item.enchantedBook)) holder.remove(type);
        else holder.set(type, levels);
    }

    /** Effective levels exclude stored books and unresolved definitions. Never rewrite raw levels on lookup. */
    public static int getLevel(HolderLookup.Provider lookup, ItemStack stack, Identifier id) {
        var legacy = BuiltInRegistries.ENCHANTMENT.getValue(id);
        if (legacy != null) return stack.getEnchantmentLevel(BuiltInRegistries.ENCHANTMENT.wrapAsHolder(legacy));
        var def = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).map(r -> r.getValue(id)).orElse(null);
        if (def == null || !supports(def, stack, false)) return 0;
        int level = ((IItemExtension)stack.getItem()).getEnchantmentLevel(stack, id, def,
                getDataEnchantments(stack, false).level(id));
        return Math.clamp(level, 0, def.maxLevel());
    }

    public static Map<Identifier, Integer> getAllLevels(HolderLookup.Provider lookup, ItemStack stack) {
        return Map.copyOf(((IItemExtension)stack.getItem()).getAllEnchantments(stack, lookup));
    }

    public static Map<Identifier, Integer> collectLevels(HolderLookup.Provider lookup, ItemStack stack) {
        var levels = new TreeMap<Identifier, Integer>();
        var nativeLevels = ((IItemStackExtension) (Object) stack).getAllEnchantments(BuiltInRegistries.ENCHANTMENT);
        nativeLevels.levels().forEach((id, level) -> {
            if (BuiltInRegistries.ENCHANTMENT.containsKey(id)) levels.put(id, level);
        });
        lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).ifPresent(registry ->
                registry.keySet().forEach(id -> {
                    int level = getLevel(lookup, stack, id);
                    if (level > 0) levels.put(id, level);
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
        var extension = (IItemStackExtension)(Object)stack;
        return table ? extension.isPrimaryItemFor(definition) : extension.supportsEnchantment(definition);
    }

    /** Validated upgrades preserve unresolved component entries. Raw setters remain available for migration. */
    public static boolean apply(HolderLookup.Provider lookup, ItemStack stack, Identifier id, int level) {
        if (stack.stackSize < 1) return false;
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
        var legacy = BuiltInRegistries.ENCHANTMENT.getValue(id);
        boolean book = stack.getItem() == Item.enchantedBook;
        var item = (IItemExtension)stack.getItem();
        int max;
        if (legacy != null) {
            if (!book && !((net.neoforged.neoforge.common.extensions.IEnchantmentExtension)legacy)
                    .canApplyAtEnchantingTable(stack)) return false;
            level = item.applyEnchantments(stack, legacy, level);
            max = legacy.hasLevels() ? legacy.getNumLevels() : 1;
        } else {
            var def = registry == null ? null : registry.getValue(id);
            if (def == null || !book && !supports(def, stack, false)) return false;
            level = item.applyEnchantments(stack, id, level);
            max = def.maxLevel();
        }
        if (level < 1 || level > max) return false;
        var existing = getDataEnchantments(stack, book);
        if (existing.level(id) >= level || existing.level(id) == 0 && existing.levels().size() >= ItemEnchantments.LIMIT)
            return false;
        for (var other : existing.levels().keySet()) {
            if (id.equals(other)) continue;
            if ((BuiltInRegistries.ENCHANTMENT.getValue(other) != null || registry != null && registry.containsKey(other))
                    && !compatible(lookup, id, other)) return false;
        }
        setDataEnchantments(stack, book, existing.with(id, level));
        return true;
    }

    /** Merge a stored book without consuming either input. A failed merge has no output. */
    public static ItemStack mergeBook(HolderLookup.Provider lookup, ItemStack left, ItemStack right, ItemStack nativeOutput) {
        if (left == null || left.stackSize != 1 || right == null || right.getItem() != Item.enchantedBook) return nativeOutput;
        var stored = definitionEntries(right, true);
        if (nativeOutput != null) {
            var data = getDataEnchantments(left, false);
            for (var id : data.levels().keySet()) {
                if (lookup.registryOrThrow(Registries.ENCHANTMENT_DEFINITION).containsKey(id))
                    for (var legacy : ((IItemStackExtension)(Object) nativeOutput).getAllEnchantments(BuiltInRegistries.ENCHANTMENT).levels().keySet())
                        if (BuiltInRegistries.ENCHANTMENT.containsKey(legacy) && !compatible(lookup, id, legacy)) return null;
            }
        }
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

    private record Choice(Identifier id, int level, int weight, net.minecraft.Enchantment legacy,
                          EnchantmentDefinition definition) {
        boolean ranked() { return legacy == null ? definition.maxLevel() > 1 : legacy.hasLevels(); }

        int cost() {
            if (legacy == null) return definition.minimumCost(level);
            return ranked() ? legacy.getMinEnchantmentLevelsCost(level) : legacy.getMinEnchantmentLevelsCost();
        }
    }

    /** Use MITE's shared power budget for up to three picks. Null delegates to the native table. */
    public static ItemStack rollTable(HolderLookup.Provider lookup, ItemStack input, int power, java.util.Random random) {
        var definitions = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
        if (definitions == null || definitions.size() == 0 || input.stackSize != 1 || power <= 0
                || enchantability(input) <= 0 || !input.isEnchantable()) return null;
        boolean book = input.getItem() == Item.book;
        var eligible = new TreeMap<Identifier, EnchantmentDefinition>();
        for (var id : definitions.keySet()) {
            var def = definitions.getValueOrThrow(id);
            if ((book || supports(def, input, true)) && def.minimumCost(1) <= power * 1.25F) eligible.put(id, def);
        }
        if (eligible.isEmpty()) return null;
        int remaining = Math.max(1, (int)(power * (1F + (random.nextFloat() - 0.5F) * 0.5F)));
        var picks = new java.util.ArrayList<Choice>();
        do {
            var pool = new java.util.ArrayList<Choice>();
            for (var entry : eligible.entrySet()) {
                var def = entry.getValue();
                int rank = def.levelForCost(remaining);
                if (rank > 0) pool.add(new Choice(entry.getKey(), rank, def.effectiveWeight(), null, def));
            }
            for (var legacy : BuiltInRegistries.ENCHANTMENT) {
                if (legacy.getWeight() <= 0 || !book && !((net.neoforged.neoforge.common.extensions.IEnchantmentExtension)
                        legacy).canApplyAtEnchantingTable(input)) continue;
                int rank = legacy.hasLevels() ? legacy.getNumLevels() : 1;
                while (rank > 0 && (legacy.hasLevels() ? legacy.getMinEnchantmentLevelsCost(rank)
                        : legacy.getMinEnchantmentLevelsCost()) > remaining) rank--;
                if (rank > 0) pool.add(new Choice(BuiltInRegistries.ENCHANTMENT.getKey(legacy), rank,
                        legacy.getWeight(), legacy, null));
            }
            pool.removeIf(candidate -> picks.stream().anyMatch(old -> !compatible(lookup, candidate.id, old.id)));
            if (pool.isEmpty()) break;
            long roll = random.nextLong(pool.stream().mapToLong(Choice::weight).sum());
            for (var choice : pool) {
                roll -= choice.weight;
                if (roll >= 0) continue;
                if (picks.size() < 2 && pool.size() > 1 && choice.ranked() && random.nextInt(2) == 0)
                    choice = new Choice(choice.id, random.nextInt(choice.level) + 1, choice.weight,
                            choice.legacy, choice.definition);
                picks.add(choice);
                remaining -= choice.cost() + 5;
                break;
            }
        } while (remaining >= 5 && picks.size() < 3);
        if (picks.isEmpty()) return null;
        var result = input.copy();
        if (book) ((IItemStackExtension)(Object) result).changeItemPreservingComponents(Item.enchantedBook);
        Collections.shuffle(picks, random);
        for (var pick : picks) {
            if (pick.legacy == null) {
                if (!apply(lookup, result, pick.id, pick.level)) return null;
            } else if (book) Item.enchantedBook.addEnchantment(result, new net.minecraft.EnchantmentData(pick.legacy, pick.level));
            else if (!addNative(result, pick.legacy, pick.level)) return null;
            if (book) break;
        }
        return result;
    }

    /** A refused native write leaves the tag list unchanged. Only used on preview copies. */
    public static boolean addNative(ItemStack result, net.minecraft.Enchantment enchantment, int level) {
        var tags = result.getEnchantmentTagList();
        int before = tags == null ? 0 : tags.tagCount();
        result.addEnchantment(enchantment, level);
        tags = result.getEnchantmentTagList();
        return tags != null && tags.tagCount() > before;
    }
}

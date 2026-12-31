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
        var enchantable = stack.get(DataComponents.ENCHANTABLE);
        return enchantable == null ? 0 : enchantable.value();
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

    /** The R196 anvil and tooltip already process entries projected to native NBT. */
    public static ItemEnchantments nonNativeEntries(ItemStack stack, boolean stored) {
        var all = getDataEnchantments(stack, stored);
        if (all.levels().isEmpty()) return all;
        var result = new TreeMap<>(all.levels());
        result.keySet().removeIf(id -> BuiltInRegistries.NATIVE_ENCHANTMENT.getValue(id) != null);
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
        var legacy = BuiltInRegistries.NATIVE_ENCHANTMENT.getValue(id);
        var def = lookup.lookupRegistry(Registries.ENCHANTMENT).map(r -> r.getValue(id)).orElse(null);
        if (def == null || !supports(def, stack, false)) return 0;
        int level = legacy != null ? stack.getEnchantmentLevel(BuiltInRegistries.NATIVE_ENCHANTMENT.wrapAsHolder(legacy))
                : ((IItemExtension)stack.getItem()).getEnchantmentLevel(stack, id, def,
                getDataEnchantments(stack, false).level(id));
        return Math.clamp(level, 0, def.maxLevel());
    }

    public static Map<Identifier, Integer> getAllLevels(HolderLookup.Provider lookup, ItemStack stack) {
        return Map.copyOf(((IItemExtension)stack.getItem()).getAllEnchantments(stack, lookup));
    }

    public static Map<Identifier, Integer> collectLevels(HolderLookup.Provider lookup, ItemStack stack) {
        var levels = new TreeMap<Identifier, Integer>();
        lookup.lookupRegistry(Registries.ENCHANTMENT).ifPresent(registry ->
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
        var definitions = lookup.lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        if (definitions == null) return false;
        var x = definitions.getValue(first);
        var y = definitions.getValue(second);
        return x != null && y != null && !x.exclusiveSet().contains(definitions, second)
                && !y.exclusiveSet().contains(definitions, first);
    }

    public static boolean supports(EnchantmentDefinition definition, ItemStack stack, boolean table) {
        var extension = (IItemStackExtension)(Object)stack;
        return table ? extension.isPrimaryItemFor(definition) : extension.supportsEnchantment(definition);
    }

    /** Validated upgrades preserve unresolved component entries. Raw setters remain available for migration. */
    public static boolean apply(HolderLookup.Provider lookup, ItemStack stack, Identifier id, int level) {
        if (stack.stackSize < 1) return false;
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        var legacy = BuiltInRegistries.NATIVE_ENCHANTMENT.getValue(id);
        boolean book = stack.getItem() == Item.enchantedBook;
        var item = (IItemExtension)stack.getItem();
        var def = registry == null ? null : registry.getValue(id);
        if (def == null || !book && !supports(def, stack, false)) return false;
        level = legacy == null ? item.applyEnchantments(stack, id, level) : item.applyEnchantments(stack, legacy, level);
        if (level < 1 || level > def.maxLevel()) return false;
        var existing = getDataEnchantments(stack, book);
        if (existing.level(id) >= level || existing.level(id) == 0 && existing.levels().size() >= ItemEnchantments.LIMIT)
            return false;
        for (var other : existing.levels().keySet()) {
            if (id.equals(other)) continue;
            if (registry.containsKey(other)
                    && !compatible(lookup, id, other)) return false;
        }
        setDataEnchantments(stack, book, existing.with(id, level));
        return true;
    }

    /** Merge a stored book without consuming either input. A failed merge has no output. */
    public static ItemStack mergeBook(HolderLookup.Provider lookup, ItemStack left, ItemStack right, ItemStack nativeOutput) {
        if (left == null || left.stackSize != 1 || right == null || right.getItem() != Item.enchantedBook) return nativeOutput;
        var stored = nonNativeEntries(right, true);
        if (nativeOutput != null) {
            var data = nonNativeEntries(left, false);
            for (var id : data.levels().keySet()) {
                if (lookup.registryOrThrow(Registries.ENCHANTMENT).containsKey(id))
                    for (var legacy : ((IItemStackExtension)(Object) nativeOutput).getAllEnchantments(BuiltInRegistries.NATIVE_ENCHANTMENT).levels().keySet())
                        if (BuiltInRegistries.NATIVE_ENCHANTMENT.containsKey(legacy) && !compatible(lookup, id, legacy)) return null;
            }
        }
        if (stored.levels().isEmpty()) return nativeOutput;
        // Do not silently discard native entries on a mixed book when the native merge was rejected.
        if (nativeOutput == null && right.getStoredEnchantmentTagList() != null
                && right.getStoredEnchantmentTagList().tagCount() > 0) return null;
        var registry = lookup.lookupRegistry(Registries.ENCHANTMENT).orElse(null);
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

    private record Choice(Identifier id, int level, int weight, EnchantmentDefinition definition) {}

    public static ItemStack rollTable(HolderLookup.Provider lookup, ItemStack input, int power, java.util.Random random) {
        if (enchantability(input) <= 0 || !input.isEnchantable()) return null;
        return roll(lookup, input, power, random, java.util.Optional.empty());
    }

    /** Spend the R196 power budget on up to three compatible definitions. */
    public static ItemStack roll(HolderLookup.Provider lookup, ItemStack input, int power, java.util.Random random,
                                 java.util.Optional<net.minecraft.advancements.predicates.PredicateTargets> options) {
        var definitions = lookup.lookupRegistry(Registries.ENCHANTMENT).orElse(null);
        if (definitions == null || input.stackSize != 1 || power <= 0) return null;
        boolean book = input.getItem() == Item.book;
        // Keep pack and network snapshots in the same namespace-first order for seeded rolls.
        var eligible = new TreeMap<Identifier, EnchantmentDefinition>(
                java.util.Comparator.comparing(Identifier::getNamespace).thenComparing(Identifier::getPath));
        for (var id : definitions.keySet()) {
            var def = definitions.getValueOrThrow(id);
            if (options.isPresent() && !options.get().matches(definitions, id)) continue;
            if (book || supports(def, input, true)) eligible.put(id, def);
        }
        if (eligible.isEmpty()) return null;
        int remaining = Math.max(1, (int)(power * (1F + (random.nextFloat() - 0.5F) * 0.5F)));
        var picks = new java.util.ArrayList<Choice>();
        do {
            var pool = new java.util.ArrayList<Choice>();
            for (var entry : eligible.entrySet()) {
                var def = entry.getValue();
                int rank = def.levelForCost(remaining);
                if (rank > 0) pool.add(new Choice(entry.getKey(), rank, def.weight(), def));
            }
            pool.removeIf(candidate -> picks.stream().anyMatch(old -> !compatible(lookup, candidate.id, old.id)));
            if (pool.isEmpty()) break;
            long roll = random.nextLong(pool.stream().mapToLong(Choice::weight).sum());
            for (var choice : pool) {
                roll -= choice.weight;
                if (roll >= 0) continue;
                picks.add(choice);
                remaining -= Math.clamp(choice.definition.minimumCost(choice.level), 0, remaining) + 5;
                break;
            }
        } while (remaining >= 5 && picks.size() < 3);
        if (picks.isEmpty()) return null;
        var result = input.copy();
        if (book) ((IItemStackExtension)(Object) result).changeItemPreservingComponents(Item.enchantedBook);
        Collections.shuffle(picks, random);
        for (var pick : picks) {
            if (!apply(lookup, result, pick.id, pick.level)) return null;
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

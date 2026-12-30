package net.minecraft.advancements.criterion;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Full 26.4 enchantment predicate: optional enchantment holder set (ids or #tag) and level bounds. */
public record EnchantmentPredicate(Optional<PredicateTargets> enchantments, MinMaxBounds.Ints level) {
    public static final Codec<EnchantmentPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            PredicateTargets.CODEC.optionalFieldOf("enchantments").forGetter(EnchantmentPredicate::enchantments),
            MinMaxBounds.Ints.CODEC.optionalFieldOf("levels", MinMaxBounds.Ints.ANY).forGetter(EnchantmentPredicate::level)
    ).apply(i, EnchantmentPredicate::new));

    public EnchantmentPredicate(Identifier enchantment, MinMaxBounds.Ints level) {
        this(Optional.of(PredicateTargets.ofId(enchantment)), level);
    }

    public boolean containedIn(Map<Identifier, Integer> levels, HolderLookup.Provider registries) {
        if (enchantments.isPresent()) {
            var targets = enchantments.get();
            for (var entry : levels.entrySet()) {
                if (matchesTarget(targets, entry.getKey(), registries) && level.matches(entry.getValue())) {
                    return true;
                }
            }
            return false;
        }
        if (level.isAny()) return !levels.isEmpty();
        for (int actual : levels.values()) if (level.matches(actual)) return true;
        return false;
    }

    public boolean matches(ItemStack stack, boolean stored, HolderLookup.Provider registries) {
        return containedIn(Runtime.collectLevels(stack, stored, registries), registries);
    }

    private static boolean matchesTarget(PredicateTargets targets, Identifier id, HolderLookup.Provider registries) {
        if (targets.tag().isEmpty()) return targets.matchesId(id);
        return Runtime.matchesTag(targets, id, registries);
    }

    private static final class Runtime {
        static Map<Identifier, Integer> collectLevels(ItemStack stack, boolean stored, HolderLookup.Provider registries) {
            if (stack == null) return Map.of();
            if (!stored) return EnchantmentHelper.collectLevels(registries, stack);
            var map = new TreeMap<Identifier, Integer>(EnchantmentHelper.getDataEnchantments(stack, true).levels());
            var tags = stack.getStoredEnchantmentTagList();
            if (tags != null) {
                for (var entry : net.minecraft.EnchantmentHelper.getEnchantmentsMapFromTags(tags).entrySet()) {
                    var e = (Map.Entry<?, ?>) entry;
                    var ench = net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT.byId((Integer) e.getKey());
                    if (ench != null) {
                        var key = net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT.getKey(ench);
                        if (key != null) map.put(key, (Integer) e.getValue());
                    }
                }
            }
            return map;
        }

        static boolean matchesTag(PredicateTargets targets, Identifier id, HolderLookup.Provider registries) {
            if (targets.matches(net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT, id)) return true;
            return registries.lookupRegistry(net.minecraft.core.registries.Registries.ENCHANTMENT_DEFINITION)
                    .map(r -> targets.matches(r, id)).orElse(false);
        }
    }
}

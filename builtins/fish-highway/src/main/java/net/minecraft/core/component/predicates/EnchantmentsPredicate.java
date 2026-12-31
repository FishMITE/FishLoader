package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.Ints;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public interface EnchantmentsPredicate extends DataComponentPredicate {
    List<EnchantmentPredicate> enchantments();

    @Override default boolean matches(DataComponentGetter getter) { return matches(getter, HolderLookup.Provider.builtins()); }

    @Override default boolean matches(DataComponentGetter getter, HolderLookup.Provider lookup) {
        boolean stored = this instanceof StoredEnchantments;
        if (getter instanceof net.minecraft.ItemStack stack)
            return enchantments().stream().allMatch(p -> p.matches(stack, stored, lookup));
        var values = getter.get(stored ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS);
        return values != null && enchantments().stream().allMatch(p -> p.containedIn(values.levels(), lookup));
    }

    record Enchantments(List<EnchantmentPredicate> enchantments) implements EnchantmentsPredicate {
        public Enchantments { enchantments = List.copyOf(enchantments); }
        public static final Codec<Enchantments> CODEC = EnchantmentPredicate.CODEC.listOf(0, 256)
                .xmap(Enchantments::new, Enchantments::enchantments);
    }

    record StoredEnchantments(List<EnchantmentPredicate> enchantments) implements EnchantmentsPredicate {
        public StoredEnchantments { enchantments = List.copyOf(enchantments); }
        public static final Codec<StoredEnchantments> CODEC = EnchantmentPredicate.CODEC.listOf(0, 256)
                .xmap(StoredEnchantments::new, StoredEnchantments::enchantments);
    }

    @Override default boolean covers(DataComponentType<?> component) {
        return component == (this instanceof StoredEnchantments ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS);
    }
}

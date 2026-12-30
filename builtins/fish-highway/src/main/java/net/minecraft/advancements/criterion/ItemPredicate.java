package net.minecraft.advancements.criterion;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import java.util.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;

/** Full 26.4 ItemPredicate: items, count, and flattened DataComponentMatchers (components + predicates). */
public record ItemPredicate(Optional<HolderSet<Item>> items, MinMaxBounds.Ints count, DataComponentMatchers components) {
    public static final Codec<ItemPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            RegistryCodecs.holderSet(Registries.ITEM).optionalFieldOf("items").forGetter(ItemPredicate::items),
            MinMaxBounds.Ints.CODEC.optionalFieldOf("count", MinMaxBounds.Ints.ANY).forGetter(ItemPredicate::count),
            DataComponentMatchers.CODEC.forGetter(ItemPredicate::components)
    ).apply(i, ItemPredicate::new));

    public boolean test(ItemStack stack, HolderLookup.Provider registries) {
        if (stack == null) return false;
        return Runtime.test(this, stack, registries);
    }

    public static Builder item() { return new Builder(); }

    public static final class Builder {
        private Optional<HolderSet<Item>> items = Optional.empty();
        private MinMaxBounds.Ints count = MinMaxBounds.Ints.ANY;
        private DataComponentMatchers components = DataComponentMatchers.ANY;

        public Builder of(HolderSet<Item> values) {
            items = Optional.of(values);
            return this;
        }
        public Builder of(Item... values) {
            return of(HolderSet.direct(BuiltInRegistries.ITEM::wrapAsHolder, values));
        }
        public Builder of(net.minecraft.core.HolderGetter<Item> lookup, TagKey<Item> tag) {
            return of(lookup.getOrThrow(tag));
        }
        public Builder withCount(MinMaxBounds.Ints count) {
            this.count = Objects.requireNonNull(count);
            return this;
        }
        public Builder withComponents(DataComponentMatchers components) {
            this.components = Objects.requireNonNull(components);
            return this;
        }
        public ItemPredicate build() {
            return new ItemPredicate(items, count, components);
        }
    }

    private static final class Runtime {
        static boolean test(ItemPredicate predicate, ItemStack stack, HolderLookup.Provider registries) {
            if (predicate.items.isPresent()) {
                if (!predicate.items.get().contains(BuiltInRegistries.ITEM.wrapAsHolder(stack.getItem()))) return false;
            }
            if (!predicate.count.matches(stack.stackSize)) return false;
            return predicate.components.test(stack, registries);
        }
    }
}

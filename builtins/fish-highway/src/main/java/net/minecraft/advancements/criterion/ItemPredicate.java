package net.minecraft.advancements.criterion;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

/** Full 26.4 ItemPredicate: items, count, and flattened DataComponentMatchers (components + predicates). */
public record ItemPredicate(Optional<PredicateTargets> items, MinMaxBounds.Ints count, DataComponentMatchers components) {
    public static final Codec<ItemPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            PredicateTargets.CODEC.optionalFieldOf("items").forGetter(ItemPredicate::items),
            MinMaxBounds.Ints.CODEC.optionalFieldOf("count", MinMaxBounds.Ints.ANY).forGetter(ItemPredicate::count),
            DataComponentMatchers.CODEC.forGetter(ItemPredicate::components)
    ).apply(i, ItemPredicate::new));

    public boolean test(ItemStack stack, HolderLookup.Provider registries) {
        if (stack == null) return false;
        return Runtime.test(this, stack, registries);
    }

    public static Builder item() { return new Builder(); }

    public static final class Builder {
        private Optional<PredicateTargets> items = Optional.empty();
        private MinMaxBounds.Ints count = MinMaxBounds.Ints.ANY;
        private DataComponentMatchers components = DataComponentMatchers.ANY;

        public Builder of(Identifier... ids) {
            items = Optional.of(PredicateTargets.ofIds(ids));
            return this;
        }
        public Builder of(Object item) {
            items = Optional.of(PredicateTargets.ofId(resolveId(item)));
            return this;
        }
        public Builder ofTag(TagKey<?> tag) {
            items = Optional.of(PredicateTargets.ofTag(tag));
            return this;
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
        private static Identifier resolveId(Object item) {
            if (item instanceof Identifier id) return id;
            if (item instanceof net.minecraft.resources.ResourceKey<?> key) return key.identifier();
            if (item instanceof net.minecraft.core.Holder<?> holder) return holder.unwrapKey().orElseThrow().identifier();
            if (item instanceof java.util.function.Supplier<?> sup) return resolveId(sup.get());
            return Runtime.itemId(item);
        }
    }

    private static final class Runtime {
        static Identifier itemId(Object obj) {
            if (obj instanceof Item item) return BuiltInRegistries.ITEM.getKey(item);
            throw new IllegalArgumentException("Unsupported item reference: " + obj);
        }

        static boolean test(ItemPredicate predicate, ItemStack stack, HolderLookup.Provider registries) {
            if (predicate.items.isPresent()) {
                var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (!predicate.items.get().matches(BuiltInRegistries.ITEM, id)) return false;
            }
            if (!predicate.count.matches(stack.stackSize)) return false;
            return predicate.components.test(stack, registries);
        }
    }
}

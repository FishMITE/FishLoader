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

public record ContainerPredicate(Optional<CollectionPredicate<ItemPredicate>> items) implements DataComponentPredicate {
    public static final Codec<ContainerPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(Codec.lazyInitialized(() -> ItemPredicate.CODEC)).optionalFieldOf("items")
                    .forGetter(ContainerPredicate::items)
    ).apply(i, ContainerPredicate::new)));

    @Override public boolean matches(DataComponentGetter getter) { return matches(getter, HolderLookup.Provider.builtins()); }

    @Override public boolean matches(DataComponentGetter getter, HolderLookup.Provider lookup) {
        var value = getter.get(DataComponents.CONTAINER);
        if (value == null) return false;
        if (items.isEmpty()) return true;
        var occupied = new ArrayList<net.minecraft.ItemStack>();
        for (int slot = 0; slot < value.getSlots(); slot++)
            if (value.getSlot(slot).amount() > 0) occupied.add(value.copyStackInSlot(slot));
        return items.get().test(occupied, (condition, stack) -> condition.test(stack, lookup));
    }

    @Override public boolean covers(DataComponentType<?> component) {
        return component == DataComponents.CONTAINER;
    }
}

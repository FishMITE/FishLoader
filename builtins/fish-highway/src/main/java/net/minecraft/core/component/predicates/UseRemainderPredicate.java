package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.Ints;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record UseRemainderPredicate(ItemPredicate item) implements DataComponentPredicate {
    public static final Codec<UseRemainderPredicate> CODEC = Codec.lazyInitialized(() -> ItemPredicate.CODEC)
            .xmap(UseRemainderPredicate::new, UseRemainderPredicate::item);

    @Override public boolean matches(DataComponentGetter getter) { return matches(getter, HolderLookup.Provider.builtins()); }

    @Override public boolean matches(DataComponentGetter getter, HolderLookup.Provider lookup) {
        var value = getter.get(DataComponents.USE_REMAINDER);
        return value != null && item.test(value.create(), lookup);
    }

    @Override public boolean covers(DataComponentType<?> component) {
        return component == DataComponents.USE_REMAINDER;
    }
}

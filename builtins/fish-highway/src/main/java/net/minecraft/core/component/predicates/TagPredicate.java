package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.Ints;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record TagPredicate(DataComponentType<CustomData> componentType, CustomData expected)
        implements SingleComponentItemPredicate<CustomData> {
    static Codec<TagPredicate> codec(DataComponentType<CustomData> type) {
        return CustomData.CODEC.xmap(tag -> new TagPredicate(type, tag), TagPredicate::expected)
                .validate(v -> v.componentType == type ? com.mojang.serialization.DataResult.success(v)
                        : com.mojang.serialization.DataResult.error(() -> "Wrong component for predicate"));
    }

    @Override public boolean matches(CustomData value) {
        return NbtPredicate.compareNbt(expected.copyTag(), value.copyTag(), true);
    }
}

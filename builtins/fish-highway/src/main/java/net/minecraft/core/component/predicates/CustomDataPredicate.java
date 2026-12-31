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

public record CustomDataPredicate(NbtPredicate nbt) implements SingleComponentItemPredicate<CustomData> {
    public static final Codec<CustomDataPredicate> CODEC = NbtPredicate.CODEC.xmap(CustomDataPredicate::new, CustomDataPredicate::nbt);
    @Override public DataComponentType<CustomData> componentType() { return DataComponents.CUSTOM_DATA; }
    @Override public boolean matches(CustomData value) { return nbt.matches(value.copyTag()); }
}

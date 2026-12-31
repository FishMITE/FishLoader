package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record AttributeModifiersPredicate(Optional<CollectionPredicate<AttributeEntryPredicate>> modifiers) implements SingleComponentItemPredicate<ItemAttributeModifiers> {
    public static final Codec<AttributeModifiersPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(AttributeEntryPredicate.CODEC).optionalFieldOf("modifiers").forGetter(AttributeModifiersPredicate::modifiers)
    ).apply(i, AttributeModifiersPredicate::new)));

    @Override public DataComponentType<ItemAttributeModifiers> componentType() { return DataComponents.ATTRIBUTE_MODIFIERS; }

    public boolean matches(ItemAttributeModifiers value) {
        return (modifiers.isEmpty() || modifiers.get().test(value.modifiers(), AttributeEntryPredicate::matches));
    }

    @Override public boolean matches(DataComponentGetter getter) {
        if (getter instanceof net.minecraft.ItemStack stack)
            return matches(((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack).getEquipmentModifiers());
        return SingleComponentItemPredicate.super.matches(getter);
    }
}

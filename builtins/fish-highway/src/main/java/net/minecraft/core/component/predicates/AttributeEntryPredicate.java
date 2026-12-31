package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.*;
import net.minecraft.world.entity.EquipmentSlot;

public record AttributeEntryPredicate(Optional<PredicateTargets> attribute,
        Optional<Identifier> id,
        Doubles amount,
        Optional<ItemAttributeModifiers.Operation> operation,
        Optional<EquipmentSlot> slot) {
    public static final Codec<AttributeEntryPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            PredicateTargets.CODEC.optionalFieldOf("attribute").forGetter(AttributeEntryPredicate::attribute),
            Identifier.CODEC.optionalFieldOf("id").forGetter(AttributeEntryPredicate::id),
            Doubles.CODEC.optionalFieldOf("amount", Doubles.ANY).forGetter(AttributeEntryPredicate::amount),
            PredicateCodecs.enumeration(ItemAttributeModifiers.Operation.class).optionalFieldOf("operation").forGetter(AttributeEntryPredicate::operation),
            PredicateCodecs.enumeration(EquipmentSlot.class).optionalFieldOf("slot").forGetter(AttributeEntryPredicate::slot)
    ).apply(i, AttributeEntryPredicate::new)));

    public boolean matches(ItemAttributeModifiers.Entry value) {
        return (attribute.isEmpty() || attribute.get().matches(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE, value.attribute().unwrapKey().orElseThrow().identifier()))
                && (id.isEmpty() || id.get().equals(value.id()))
                && amount.matches(value.amount())
                && (operation.isEmpty() || operation.get().equals(value.operation()))
                && (slot.isEmpty() || slot.get().equals(value.slot()));
    }
}

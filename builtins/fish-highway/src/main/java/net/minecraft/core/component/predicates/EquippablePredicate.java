package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.Equippable;

public record EquippablePredicate(Optional<EquipmentSlot> slot,
        Optional<String> equipSound,
        Optional<net.minecraft.core.HolderSet<net.minecraft.world.entity.EntityType<?>>> allowedEntities,
        Optional<Boolean> dispensable,
        Optional<Boolean> swappable,
        Optional<Boolean> damageOnHurt,
        Optional<Boolean> equipOnInteract) implements SingleComponentItemPredicate<Equippable> {
    public static final Codec<EquippablePredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            PredicateCodecs.enumeration(EquipmentSlot.class).optionalFieldOf("slot").forGetter(EquippablePredicate::slot),
            Codec.STRING.optionalFieldOf("equip_sound").forGetter(EquippablePredicate::equipSound),
            net.minecraft.core.registries.codec.RegistryCodecs.holderSet(net.minecraft.core.registries.Registries.ENTITY_TYPE).optionalFieldOf("allowed_entities").forGetter(EquippablePredicate::allowedEntities),
            Codec.BOOL.optionalFieldOf("dispensable").forGetter(EquippablePredicate::dispensable),
            Codec.BOOL.optionalFieldOf("swappable").forGetter(EquippablePredicate::swappable),
            Codec.BOOL.optionalFieldOf("damage_on_hurt").forGetter(EquippablePredicate::damageOnHurt),
            Codec.BOOL.optionalFieldOf("equip_on_interact").forGetter(EquippablePredicate::equipOnInteract)
    ).apply(i, EquippablePredicate::new)));

    @Override public DataComponentType<Equippable> componentType() { return DataComponents.EQUIPPABLE; }

    public boolean matches(Equippable value) {
        return (slot.isEmpty() || slot.get().equals(value.slot()))
                && (equipSound.isEmpty() || equipSound.get().equals(value.equipSound()))
                && (allowedEntities.isEmpty() || allowedEntities.equals(value.allowedEntities()))
                && (dispensable.isEmpty() || dispensable.get().equals(value.dispensable()))
                && (swappable.isEmpty() || swappable.get().equals(value.swappable()))
                && (damageOnHurt.isEmpty() || damageOnHurt.get().equals(value.damageOnHurt()))
                && (equipOnInteract.isEmpty() || equipOnInteract.get().equals(value.equipOnInteract()));
    }
}

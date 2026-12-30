package net.minecraft.world.item.equipment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.EntityLivingBase;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

public record Equippable(EquipmentSlot slot, String equipSound, Optional<net.minecraft.core.HolderSet<net.minecraft.world.entity.EntityType<?>>> allowedEntities, boolean dispensable, boolean swappable, boolean damageOnHurt, boolean equipOnInteract) {
    public static final Codec<Equippable> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.xmap(s -> EquipmentSlot.valueOf(s.toUpperCase(Locale.ROOT)), s -> s.name().toLowerCase(Locale.ROOT)).fieldOf("slot").forGetter(Equippable::slot),
            Codec.string(0, 256).optionalFieldOf("equip_sound", "").forGetter(Equippable::equipSound),
            net.minecraft.core.registries.codec.RegistryCodecs.holderSet(net.minecraft.core.registries.Registries.ENTITY_TYPE).optionalFieldOf("allowed_entities").forGetter(Equippable::allowedEntities),
            Codec.BOOL.optionalFieldOf("dispensable", true).forGetter(Equippable::dispensable),
            Codec.BOOL.optionalFieldOf("swappable", true).forGetter(Equippable::swappable),
            Codec.BOOL.optionalFieldOf("damage_on_hurt", true).forGetter(Equippable::damageOnHurt),
            Codec.BOOL.optionalFieldOf("equip_on_interact", false).forGetter(Equippable::equipOnInteract)
    ).apply(i, Equippable::new));

    public Equippable {
        Objects.requireNonNull(slot);
        Objects.requireNonNull(allowedEntities);
        if (equipSound.length() > 256) throw new IllegalArgumentException("Invalid equipment sound");
    }

    public Equippable(EquipmentSlot slot) { this(slot, "", Optional.empty(), true, true, true, false); }
    public boolean allows(EntityLivingBase target) {
        return allowedEntities.isEmpty() || target != null && allowedEntities.get().contains(ENTITY_TYPE.wrapAsHolder(target.getType()));
    }
}

package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record WeaponPredicate(Ints itemDamagePerAttack,
        Doubles meleeDamageBonus) implements SingleComponentItemPredicate<Weapon> {
    public static final Codec<WeaponPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("item_damage_per_attack", Ints.ANY).forGetter(WeaponPredicate::itemDamagePerAttack),
            Doubles.CODEC.optionalFieldOf("melee_damage_bonus", Doubles.ANY).forGetter(WeaponPredicate::meleeDamageBonus)
    ).apply(i, WeaponPredicate::new)));

    @Override public DataComponentType<Weapon> componentType() { return DataComponents.WEAPON; }

    public boolean matches(Weapon value) {
        return itemDamagePerAttack.matches(value.itemDamagePerAttack())
                && meleeDamageBonus.matches(value.meleeDamageBonus());
    }
}

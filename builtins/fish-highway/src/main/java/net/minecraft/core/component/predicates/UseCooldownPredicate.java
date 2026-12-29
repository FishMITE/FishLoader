package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.*;

public record UseCooldownPredicate(Ints ticks,
        Optional<Identifier> cooldownGroup) implements SingleComponentItemPredicate<UseCooldown> {
    public static final Codec<UseCooldownPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("ticks", Ints.ANY).forGetter(UseCooldownPredicate::ticks),
            Identifier.CODEC.optionalFieldOf("cooldown_group").forGetter(UseCooldownPredicate::cooldownGroup)
    ).apply(i, UseCooldownPredicate::new)));

    @Override public DataComponentType<UseCooldown> componentType() { return DataComponents.USE_COOLDOWN; }

    public boolean matches(UseCooldown value) {
        return ticks.matches(value.ticks()) && (cooldownGroup.isEmpty() || cooldownGroup.equals(value.cooldownGroup()));
    }
}

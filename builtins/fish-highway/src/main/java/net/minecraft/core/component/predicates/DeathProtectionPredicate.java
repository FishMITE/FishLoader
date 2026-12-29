package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record DeathProtectionPredicate(Optional<CollectionPredicate<ConsumeEffectPredicate>> deathEffects) implements SingleComponentItemPredicate<DeathProtection> {
    public static final Codec<DeathProtectionPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(ConsumeEffectPredicate.CODEC).optionalFieldOf("death_effects").forGetter(DeathProtectionPredicate::deathEffects)
    ).apply(i, DeathProtectionPredicate::new)));

    @Override public DataComponentType<DeathProtection> componentType() { return DataComponents.DEATH_PROTECTION; }

    public boolean matches(DeathProtection value) {
        return (deathEffects.isEmpty() || deathEffects.get().test(value.deathEffects(), ConsumeEffectPredicate::matches));
    }
}

package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.*;

public record StatusEffectPredicate(Optional<Identifier> id,
        Ints duration,
        Ints amplifier,
        Optional<Boolean> ambient) {
    public static final Codec<StatusEffectPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.optionalFieldOf("id").forGetter(StatusEffectPredicate::id),
            Ints.CODEC.optionalFieldOf("duration", Ints.ANY).forGetter(StatusEffectPredicate::duration),
            Ints.CODEC.optionalFieldOf("amplifier", Ints.ANY).forGetter(StatusEffectPredicate::amplifier),
            Codec.BOOL.optionalFieldOf("ambient").forGetter(StatusEffectPredicate::ambient)
    ).apply(i, StatusEffectPredicate::new)));

    public boolean matches(StatusEffect value) {
        return (id.isEmpty() || id.get().equals(value.id()))
                && duration.matches(value.duration())
                && amplifier.matches(value.amplifier())
                && (ambient.isEmpty() || ambient.get().equals(value.ambient()));
    }
}

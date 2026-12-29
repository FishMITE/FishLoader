package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.*;

public record ConsumeEffectPredicate(Optional<ConsumeEffect.Kind> type,
        Optional<CollectionPredicate<StatusEffectPredicate>> effects,
        Optional<CollectionPredicate<Identifier>> remove,
        Doubles probability,
        Optional<String> sound,
        Ints diameter) {
    public static final Codec<ConsumeEffectPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            PredicateCodecs.enumeration(ConsumeEffect.Kind.class).optionalFieldOf("type").forGetter(ConsumeEffectPredicate::type),
            CollectionPredicate.codec(StatusEffectPredicate.CODEC).optionalFieldOf("effects").forGetter(ConsumeEffectPredicate::effects),
            CollectionPredicate.codec(Identifier.CODEC).optionalFieldOf("remove").forGetter(ConsumeEffectPredicate::remove),
            Doubles.CODEC.optionalFieldOf("probability", Doubles.ANY).forGetter(ConsumeEffectPredicate::probability),
            Codec.STRING.optionalFieldOf("sound").forGetter(ConsumeEffectPredicate::sound),
            Ints.CODEC.optionalFieldOf("diameter", Ints.ANY).forGetter(ConsumeEffectPredicate::diameter)
    ).apply(i, ConsumeEffectPredicate::new)));

    public boolean matches(ConsumeEffect value) {
        return (type.isEmpty() || type.get().equals(value.type()))
                && (effects.isEmpty() || effects.get().test(value.effects(), StatusEffectPredicate::matches))
                && (remove.isEmpty() || remove.get().test(value.remove(), Objects::equals))
                && probability.matches(value.probability())
                && (sound.isEmpty() || sound.get().equals(value.sound()))
                && diameter.matches(value.diameter());
    }
}

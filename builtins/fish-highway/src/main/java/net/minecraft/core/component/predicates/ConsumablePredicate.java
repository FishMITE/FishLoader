package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record ConsumablePredicate(Ints ticks,
        Optional<Boolean> drink,
        Optional<String> sound,
        Optional<Boolean> hasConsumeParticles,
        Optional<CollectionPredicate<ConsumeEffectPredicate>> onConsumeEffects) implements SingleComponentItemPredicate<Consumable> {
    public static final Codec<ConsumablePredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("ticks", Ints.ANY).forGetter(ConsumablePredicate::ticks),
            Codec.BOOL.optionalFieldOf("drink").forGetter(ConsumablePredicate::drink),
            Codec.STRING.optionalFieldOf("sound").forGetter(ConsumablePredicate::sound),
            Codec.BOOL.optionalFieldOf("has_consume_particles").forGetter(ConsumablePredicate::hasConsumeParticles),
            CollectionPredicate.codec(ConsumeEffectPredicate.CODEC).optionalFieldOf("on_consume_effects").forGetter(ConsumablePredicate::onConsumeEffects)
    ).apply(i, ConsumablePredicate::new)));

    @Override public DataComponentType<Consumable> componentType() { return DataComponents.CONSUMABLE; }

    public boolean matches(Consumable value) {
        return ticks.matches(value.ticks())
                && (drink.isEmpty() || drink.get().equals(value.drink()))
                && (sound.isEmpty() || sound.get().equals(value.sound()))
                && (hasConsumeParticles.isEmpty() || hasConsumeParticles.get().equals(value.hasConsumeParticles()))
                && (onConsumeEffects.isEmpty() || onConsumeEffects.get().test(value.onConsumeEffects(), ConsumeEffectPredicate::matches));
    }
}

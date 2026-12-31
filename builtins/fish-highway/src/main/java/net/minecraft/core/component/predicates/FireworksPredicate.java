package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record FireworksPredicate(Optional<CollectionPredicate<FireworkExplosionPredicate>> explosions,
        Ints flightDuration) implements SingleComponentItemPredicate<Fireworks> {
    public static final Codec<FireworksPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(FireworkExplosionPredicate.CODEC).optionalFieldOf("explosions").forGetter(FireworksPredicate::explosions),
            Ints.CODEC.optionalFieldOf("flight_duration", Ints.ANY).forGetter(FireworksPredicate::flightDuration)
    ).apply(i, FireworksPredicate::new)));

    @Override public DataComponentType<Fireworks> componentType() { return DataComponents.FIREWORKS; }

    public boolean matches(Fireworks value) {
        return (explosions.isEmpty() || explosions.get().test(value.explosions(), FireworkExplosionPredicate::matches))
                && flightDuration.matches(value.flightDuration());
    }
}

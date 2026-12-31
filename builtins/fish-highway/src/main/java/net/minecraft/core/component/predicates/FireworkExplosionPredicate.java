package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record FireworkExplosionPredicate(Optional<FireworkExplosion.Shape> shape,
        Optional<Boolean> hasTwinkle,
        Optional<Boolean> hasTrail,
        Optional<CollectionPredicate<Integer>> colors,
        Optional<CollectionPredicate<Integer>> fadeColors) implements SingleComponentItemPredicate<FireworkExplosion> {
    public static final Codec<FireworkExplosionPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            PredicateCodecs.enumeration(FireworkExplosion.Shape.class).optionalFieldOf("shape").forGetter(FireworkExplosionPredicate::shape),
            Codec.BOOL.optionalFieldOf("has_twinkle").forGetter(FireworkExplosionPredicate::hasTwinkle),
            Codec.BOOL.optionalFieldOf("has_trail").forGetter(FireworkExplosionPredicate::hasTrail),
            CollectionPredicate.codec(Codec.INT).optionalFieldOf("colors").forGetter(FireworkExplosionPredicate::colors),
            CollectionPredicate.codec(Codec.INT).optionalFieldOf("fade_colors").forGetter(FireworkExplosionPredicate::fadeColors)
    ).apply(i, FireworkExplosionPredicate::new)));

    @Override public DataComponentType<FireworkExplosion> componentType() { return DataComponents.FIREWORK_EXPLOSION; }

    public boolean matches(FireworkExplosion value) {
        return (shape.isEmpty() || shape.get().equals(value.shape()))
                && (hasTwinkle.isEmpty() || hasTwinkle.get().equals(value.hasTwinkle()))
                && (hasTrail.isEmpty() || hasTrail.get().equals(value.hasTrail()))
                && (colors.isEmpty() || colors.get().test(value.colors(), Objects::equals))
                && (fadeColors.isEmpty() || fadeColors.get().test(value.fadeColors(), Objects::equals));
    }
}

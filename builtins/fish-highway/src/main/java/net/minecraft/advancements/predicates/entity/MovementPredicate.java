package net.minecraft.advancements.predicates.entity;

import net.minecraft.advancements.predicates.*;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;

public record MovementPredicate(
        MinMaxBounds.Doubles x,
        MinMaxBounds.Doubles y,
        MinMaxBounds.Doubles z,
        MinMaxBounds.Doubles speed,
        MinMaxBounds.Doubles horizontalSpeed,
        MinMaxBounds.Doubles verticalSpeed,
        MinMaxBounds.Doubles fallDistance
) {
    public static final Codec<MovementPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            MinMaxBounds.Doubles.CODEC.optionalFieldOf("x", MinMaxBounds.Doubles.ANY).forGetter(MovementPredicate::x),
            MinMaxBounds.Doubles.CODEC.optionalFieldOf("y", MinMaxBounds.Doubles.ANY).forGetter(MovementPredicate::y),
            MinMaxBounds.Doubles.CODEC.optionalFieldOf("z", MinMaxBounds.Doubles.ANY).forGetter(MovementPredicate::z),
            MinMaxBounds.Doubles.CODEC.optionalFieldOf("speed", MinMaxBounds.Doubles.ANY).forGetter(MovementPredicate::speed),
            MinMaxBounds.Doubles.CODEC.optionalFieldOf("horizontal_speed", MinMaxBounds.Doubles.ANY).forGetter(MovementPredicate::horizontalSpeed),
            MinMaxBounds.Doubles.CODEC.optionalFieldOf("vertical_speed", MinMaxBounds.Doubles.ANY).forGetter(MovementPredicate::verticalSpeed),
            MinMaxBounds.Doubles.CODEC.optionalFieldOf("fall_distance", MinMaxBounds.Doubles.ANY).forGetter(MovementPredicate::fallDistance)
    ).apply(i, MovementPredicate::new));

    public boolean matches(double dx, double dy, double dz, double fall) {
        if (!x.matches(dx) || !y.matches(dy) || !z.matches(dz)) return false;
        double hSqr = dx * dx + dz * dz;
        if (!horizontalSpeed.matchesSqr(hSqr)) return false;
        if (!verticalSpeed.matches(Math.abs(dy))) return false;
        if (!speed.matchesSqr(hSqr + dy * dy)) return false;
        return fallDistance.matches(fall);
    }
}

package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record DamageReductionPredicate(Doubles horizontalBlockingAngle,
        Optional<CollectionPredicate<String>> types,
        Doubles base,
        Doubles factor) {
    public static final Codec<DamageReductionPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Doubles.CODEC.optionalFieldOf("horizontal_blocking_angle", Doubles.ANY).forGetter(DamageReductionPredicate::horizontalBlockingAngle),
            CollectionPredicate.codec(Codec.STRING).optionalFieldOf("types").forGetter(DamageReductionPredicate::types),
            Doubles.CODEC.optionalFieldOf("base", Doubles.ANY).forGetter(DamageReductionPredicate::base),
            Doubles.CODEC.optionalFieldOf("factor", Doubles.ANY).forGetter(DamageReductionPredicate::factor)
    ).apply(i, DamageReductionPredicate::new)));

    public boolean matches(BlocksAttacks.Reduction value) {
        return horizontalBlockingAngle.matches(value.horizontalBlockingAngle())
                && (types.isEmpty() || types.get().test(value.types().orElse(net.minecraft.core.HolderSet.empty()).stream().map(h -> h.unwrapKey().orElseThrow().identifier().toString()).toList(), Objects::equals))
                && base.matches(value.base())
                && factor.matches(value.factor());
    }
}

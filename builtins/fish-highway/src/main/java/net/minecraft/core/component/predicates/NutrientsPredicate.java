package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record NutrientsPredicate(Ints protein,
        Ints fats,
        Ints phytonutrients,
        Ints sugar,
        Ints insulin) implements SingleComponentItemPredicate<DataComponents.Nutrients> {
    public static final Codec<NutrientsPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("protein", Ints.ANY).forGetter(NutrientsPredicate::protein),
            Ints.CODEC.optionalFieldOf("fats", Ints.ANY).forGetter(NutrientsPredicate::fats),
            Ints.CODEC.optionalFieldOf("phytonutrients", Ints.ANY).forGetter(NutrientsPredicate::phytonutrients),
            Ints.CODEC.optionalFieldOf("sugar", Ints.ANY).forGetter(NutrientsPredicate::sugar),
            Ints.CODEC.optionalFieldOf("insulin", Ints.ANY).forGetter(NutrientsPredicate::insulin)
    ).apply(i, NutrientsPredicate::new)));

    @Override public DataComponentType<DataComponents.Nutrients> componentType() { return MiteDataComponents.NUTRITION; }

    public boolean matches(DataComponents.Nutrients value) {
        return protein.matches(value.protein())
                && fats.matches(value.fats())
                && phytonutrients.matches(value.phytonutrients())
                && sugar.matches(value.sugar())
                && insulin.matches(value.insulin());
    }
}

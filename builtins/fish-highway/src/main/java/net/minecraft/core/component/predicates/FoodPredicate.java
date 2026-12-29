package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record FoodPredicate(Ints nutrition,
        Ints satiation,
        Optional<Boolean> alwaysEat) implements SingleComponentItemPredicate<DataComponents.Food> {
    public static final Codec<FoodPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("nutrition", Ints.ANY).forGetter(FoodPredicate::nutrition),
            Ints.CODEC.optionalFieldOf("satiation", Ints.ANY).forGetter(FoodPredicate::satiation),
            Codec.BOOL.optionalFieldOf("always_eat").forGetter(FoodPredicate::alwaysEat)
    ).apply(i, FoodPredicate::new)));

    @Override public DataComponentType<DataComponents.Food> componentType() { return DataComponents.FOOD; }

    public boolean matches(DataComponents.Food value) {
        return nutrition.matches(value.nutrition())
                && satiation.matches(value.satiation())
                && (alwaysEat.isEmpty() || alwaysEat.get().equals(value.alwaysEat()));
    }
}

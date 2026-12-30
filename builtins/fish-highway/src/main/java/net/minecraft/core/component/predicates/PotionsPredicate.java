package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record PotionsPredicate(Ints potion,
        Ints customColor,
        Optional<CollectionPredicate<StatusEffectPredicate>> customEffects,
        Optional<CollectionPredicate<StatusEffectPredicate>> effects) implements SingleComponentItemPredicate<PotionContents> {
    public static final Codec<PotionsPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("potion", Ints.ANY).forGetter(PotionsPredicate::potion),
            Ints.CODEC.optionalFieldOf("custom_color", Ints.ANY).forGetter(PotionsPredicate::customColor),
            CollectionPredicate.codec(StatusEffectPredicate.CODEC).optionalFieldOf("custom_effects").forGetter(PotionsPredicate::customEffects),
            CollectionPredicate.codec(StatusEffectPredicate.CODEC).optionalFieldOf("effects").forGetter(PotionsPredicate::effects)
    ).apply(i, PotionsPredicate::new)));

    @Override public DataComponentType<PotionContents> componentType() { return DataComponents.POTION_CONTENTS; }

    public boolean matches(PotionContents value) {
        return (potion.isAny() || value.potion().filter(potion::matches).isPresent())
                && (customColor.isAny() || value.customColor().filter(customColor::matches).isPresent())
                && (customEffects.isEmpty() || customEffects.get().test(value.customEffects(), StatusEffectPredicate::matches))
                && (effects.isEmpty() || effects.get().test(value.effects().stream().map(StatusEffect::of).toList(),
                        StatusEffectPredicate::matches));
    }
}

package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record CustomModelDataPredicate(Optional<CollectionPredicate<Doubles>> floats,
        Optional<CollectionPredicate<Boolean>> flags,
        Optional<CollectionPredicate<String>> strings,
        Optional<CollectionPredicate<Integer>> colors) implements SingleComponentItemPredicate<DataComponents.CustomModelData> {
    public static final Codec<CustomModelDataPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(Doubles.CODEC).optionalFieldOf("floats").forGetter(CustomModelDataPredicate::floats),
            CollectionPredicate.codec(Codec.BOOL).optionalFieldOf("flags").forGetter(CustomModelDataPredicate::flags),
            CollectionPredicate.codec(Codec.STRING).optionalFieldOf("strings").forGetter(CustomModelDataPredicate::strings),
            CollectionPredicate.codec(Codec.INT).optionalFieldOf("colors").forGetter(CustomModelDataPredicate::colors)
    ).apply(i, CustomModelDataPredicate::new)));

    @Override public DataComponentType<DataComponents.CustomModelData> componentType() { return DataComponents.CUSTOM_MODEL_DATA; }

    public boolean matches(DataComponents.CustomModelData value) {
        return (floats.isEmpty() || floats.get().test(value.floats(), (range, v) -> range.matches(v)))
                && (flags.isEmpty() || flags.get().test(value.flags(), Objects::equals))
                && (strings.isEmpty() || strings.get().test(value.strings(), Objects::equals))
                && (colors.isEmpty() || colors.get().test(value.colors(), Objects::equals));
    }
}

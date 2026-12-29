package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;
import net.minecraft.advancements.criterion.BlockPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.AdventureModePredicate;

/** Compares the list of declared block rules, independent of a world position. */
public record AdventurePredicate(DataComponentType<AdventureModePredicate> componentType,
                                 CollectionPredicate<BlockPredicate> predicates)
        implements SingleComponentItemPredicate<AdventureModePredicate> {
    static Codec<AdventurePredicate> codec(DataComponentType<AdventureModePredicate> type) {
        return PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
                CollectionPredicate.codec(BlockPredicate.CODEC).fieldOf("predicates").forGetter(AdventurePredicate::predicates)
        ).apply(i, values -> new AdventurePredicate(type, values))));
    }

    @Override public boolean matches(AdventureModePredicate value) {
        return predicates.test(value.predicates(), Objects::equals);
    }
}

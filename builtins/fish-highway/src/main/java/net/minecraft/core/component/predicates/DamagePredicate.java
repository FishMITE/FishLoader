package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.Ints;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record DamagePredicate(Ints durability, Ints damage) implements DataComponentPredicate {
    public static final Codec<DamagePredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("durability", Ints.ANY).forGetter(DamagePredicate::durability),
            Ints.CODEC.optionalFieldOf("damage", Ints.ANY).forGetter(DamagePredicate::damage)
    ).apply(i, DamagePredicate::new)));

    @Override public boolean matches(DataComponentGetter components) {
        Integer wear = components.get(DataComponents.DAMAGE);
        if (wear == null || !damage.matches(wear)) return false;
        int capacity = DataComponents.capacity(components.getOrDefault(DataComponents.MAX_DAMAGE, 0),
                components.get(MiteDataComponents.QUALITY));
        return durability.matches(capacity - wear);
    }

    public static DamagePredicate durability(Ints range) { return new DamagePredicate(range, Ints.ANY); }

    @Override public boolean covers(DataComponentType<?> component) {
        return component == DataComponents.DAMAGE || (!durability.isAny()
                && (component == DataComponents.MAX_DAMAGE || component == MiteDataComponents.QUALITY));
    }
}

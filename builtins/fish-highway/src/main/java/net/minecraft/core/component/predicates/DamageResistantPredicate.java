package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record DamageResistantPredicate(Optional<CollectionPredicate<String>> types) implements SingleComponentItemPredicate<DamageResistant> {
    public static final Codec<DamageResistantPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(Codec.STRING).optionalFieldOf("types").forGetter(DamageResistantPredicate::types)
    ).apply(i, DamageResistantPredicate::new)));

    @Override public DataComponentType<DamageResistant> componentType() { return DataComponents.DAMAGE_RESISTANT; }

    public boolean matches(DamageResistant value) {
        return (types.isEmpty() || types.get().test(value.types().stream().map(h -> h.unwrapKey().orElseThrow().identifier().toString()).toList(), Objects::equals));
    }
}

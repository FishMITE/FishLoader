package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record MapMarkerPredicate(Optional<String> id,
        Ints type,
        Doubles x,
        Doubles z,
        Doubles rotation) {
    public static final Codec<MapMarkerPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.optionalFieldOf("id").forGetter(MapMarkerPredicate::id),
            Ints.CODEC.optionalFieldOf("type", Ints.ANY).forGetter(MapMarkerPredicate::type),
            Doubles.CODEC.optionalFieldOf("x", Doubles.ANY).forGetter(MapMarkerPredicate::x),
            Doubles.CODEC.optionalFieldOf("z", Doubles.ANY).forGetter(MapMarkerPredicate::z),
            Doubles.CODEC.optionalFieldOf("rotation", Doubles.ANY).forGetter(MapMarkerPredicate::rotation)
    ).apply(i, MapMarkerPredicate::new)));

    public boolean matches(Map.Entry<String, MapDecorations.Entry> value) {
        return (id.isEmpty() || id.get().equals(value.getKey())) && type.matches(value.getValue().type())
                && x.matches(value.getValue().x()) && z.matches(value.getValue().z()) && rotation.matches(value.getValue().rotation());
    }
}

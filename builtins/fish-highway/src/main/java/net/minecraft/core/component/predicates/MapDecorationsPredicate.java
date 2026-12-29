package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record MapDecorationsPredicate(Optional<CollectionPredicate<MapMarkerPredicate>> decorations) implements SingleComponentItemPredicate<MapDecorations> {
    public static final Codec<MapDecorationsPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(MapMarkerPredicate.CODEC).optionalFieldOf("decorations").forGetter(MapDecorationsPredicate::decorations)
    ).apply(i, MapDecorationsPredicate::new)));

    @Override public DataComponentType<MapDecorations> componentType() { return DataComponents.MAP_DECORATIONS; }

    public boolean matches(MapDecorations value) {
        return decorations.isEmpty() || decorations.get().test(value.decorations().entrySet(), MapMarkerPredicate::matches);
    }
}

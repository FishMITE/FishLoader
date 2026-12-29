package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record MapIdPredicate(Ints id) implements SingleComponentItemPredicate<net.minecraft.world.level.saveddata.maps.MapId> {
    public static final Codec<MapIdPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Ints.CODEC.optionalFieldOf("id", Ints.ANY).forGetter(MapIdPredicate::id)
    ).apply(i, MapIdPredicate::new)));

    @Override public DataComponentType<net.minecraft.world.level.saveddata.maps.MapId> componentType() { return DataComponents.MAP_ID; }

    public boolean matches(net.minecraft.world.level.saveddata.maps.MapId value) {
        return id.matches(value.id());
    }
}

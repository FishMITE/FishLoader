package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.*;

public record TooltipDisplayPredicate(Optional<Boolean> hideTooltip,
        Optional<CollectionPredicate<Identifier>> hiddenComponents) implements SingleComponentItemPredicate<DataComponents.TooltipDisplay> {
    public static final Codec<TooltipDisplayPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.BOOL.optionalFieldOf("hide_tooltip").forGetter(TooltipDisplayPredicate::hideTooltip),
            CollectionPredicate.codec(Identifier.CODEC).optionalFieldOf("hidden_components").forGetter(TooltipDisplayPredicate::hiddenComponents)
    ).apply(i, TooltipDisplayPredicate::new)));

    @Override public DataComponentType<DataComponents.TooltipDisplay> componentType() { return DataComponents.TOOLTIP_DISPLAY; }

    public boolean matches(DataComponents.TooltipDisplay value) {
        return (hideTooltip.isEmpty() || hideTooltip.get().equals(value.hideTooltip()))
                && (hiddenComponents.isEmpty() || hiddenComponents.get().test(value.hiddenComponents(), Objects::equals));
    }
}

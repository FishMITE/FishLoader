package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.*;

public record ToolPredicate(Optional<CollectionPredicate<Identifier>> blocks,
        Doubles speed,
        Ints damagePerBlock) implements SingleComponentItemPredicate<Tool> {
    public static final Codec<ToolPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(Identifier.CODEC).optionalFieldOf("blocks").forGetter(ToolPredicate::blocks),
            Doubles.CODEC.optionalFieldOf("speed", Doubles.ANY).forGetter(ToolPredicate::speed),
            Ints.CODEC.optionalFieldOf("damage_per_block", Ints.ANY).forGetter(ToolPredicate::damagePerBlock)
    ).apply(i, ToolPredicate::new)));

    @Override public DataComponentType<Tool> componentType() { return DataComponents.TOOL; }

    public boolean matches(Tool value) {
        return (blocks.isEmpty() || blocks.get().test(value.rules().stream().flatMap(rule -> rule.blocks().stream()).map(h -> h.unwrapKey().orElseThrow().identifier()).toList(), Objects::equals))
                && speed.matches(value.defaultMiningSpeed())
                && damagePerBlock.matches(value.damagePerBlock());
    }
}

package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public record MatchTool(Optional<ItemPredicate> predicate) implements LootItemCondition {
    public static final MapCodec<MatchTool> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ItemPredicate.CODEC.optionalFieldOf("predicate").forGetter(MatchTool::predicate)
    ).apply(i, MatchTool::new));

    public static LootItemCondition.Builder toolMatches(ItemPredicate.Builder builder) {
        return () -> new MatchTool(Optional.of(builder.build()));
    }

    @Override
    public boolean test(LootContext context) {
        var tool = context.getOptionalParameter(LootContextParams.TOOL);
        return predicate.isEmpty() || predicate.get().test(tool, context.getResolver());
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.TOOL); }
    @Override public LootItemConditionType getType() { return LootRegistries.MATCH_TOOL; }
}

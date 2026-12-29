package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record AnyOfCondition(List<LootItemCondition> terms) implements LootItemCondition {
    public static final MapCodec<AnyOfCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            LootItemCondition.DIRECT_CODEC.listOf().fieldOf("terms").forGetter(AnyOfCondition::terms)
    ).apply(i, AnyOfCondition::new));

    public AnyOfCondition { terms = List.copyOf(terms); }

    @Override
    public boolean test(LootContext context) {
        for (var term : terms) if (term.test(context)) return true;
        return false;
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<LootContextParam<?>>();
        for (var t : terms) set.addAll(t.getReferencedContextParams());
        return set;
    }

    @Override
    public void validate(ValidationContext context) {
        LootItemCondition.super.validate(context);
        for (int i = 0; i < terms.size(); i++) terms.get(i).validate(context.forChild(".term[" + i + "]"));
    }

    @Override public LootItemConditionType getType() { return LootRegistries.ANY_OF; }

    public static Builder anyOf(LootItemCondition.Builder... terms) {
        var b = new Builder();
        for (var t : terms) b.or(t);
        return b;
    }

    public static final class Builder implements LootItemCondition.Builder {
        private final List<LootItemCondition> list = new ArrayList<>();
        @Override public Builder or(LootItemCondition.Builder other) { list.add(other.build()); return this; }
        @Override public LootItemCondition build() { return new AnyOfCondition(list); }
    }
}

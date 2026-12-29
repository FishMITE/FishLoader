package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record AllOfCondition(List<LootItemCondition> terms) implements LootItemCondition {
    public static final MapCodec<AllOfCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            LootItemCondition.DIRECT_CODEC.listOf().fieldOf("terms").forGetter(AllOfCondition::terms)
    ).apply(i, AllOfCondition::new));

    public AllOfCondition { terms = List.copyOf(terms); }

    @Override
    public boolean test(LootContext context) {
        for (var term : terms) if (!term.test(context)) return false;
        return true;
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

    @Override public LootItemConditionType getType() { return LootRegistries.ALL_OF; }

    public static Builder allOf(LootItemCondition.Builder... terms) {
        var b = new Builder();
        for (var t : terms) b.and(t);
        return b;
    }

    public static final class Builder implements LootItemCondition.Builder {
        private final List<LootItemCondition> list = new ArrayList<>();
        @Override public Builder and(LootItemCondition.Builder other) { list.add(other.build()); return this; }
        @Override public LootItemCondition build() { return new AllOfCondition(list); }
    }
}

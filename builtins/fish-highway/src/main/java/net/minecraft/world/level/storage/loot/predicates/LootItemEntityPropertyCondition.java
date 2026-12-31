package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public record LootItemEntityPropertyCondition(
        Optional<EntityPredicate> predicate, LootContext.EntityTarget entityTarget
) implements LootItemCondition {
    public static final MapCodec<LootItemEntityPropertyCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            EntityPredicate.CODEC.optionalFieldOf("predicate").forGetter(LootItemEntityPropertyCondition::predicate),
            LootContext.EntityTarget.CODEC.fieldOf("entity").forGetter(LootItemEntityPropertyCondition::entityTarget)
    ).apply(i, LootItemEntityPropertyCondition::new));

    public static LootItemCondition.Builder entityPresent(LootContext.EntityTarget target) {
        return () -> new LootItemEntityPropertyCondition(Optional.empty(), target);
    }

    public static LootItemCondition.Builder hasProperties(LootContext.EntityTarget target, EntityPredicate.Builder predicate) {
        return () -> new LootItemEntityPropertyCondition(Optional.of(predicate.build()), target);
    }

    @Override
    public boolean test(LootContext context) {
        return Runtime.test(predicate, entityTarget, context);
    }

    private static final class Runtime {
        static boolean test(Optional<EntityPredicate> predicate, LootContext.EntityTarget entityTarget, LootContext context) {
            var entity = context.getOptionalParameter(entityTarget.getParam());
            if (entity == null) return false;
            var origin = context.getOptionalParameter(LootContextParams.ORIGIN);
            return predicate.isEmpty() || predicate.get().matches(context.getLevel(), origin, entity, context.getResolver());
        }
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ORIGIN, entityTarget.getParam());
    }
    @Override public LootItemConditionType getType() { return LootRegistries.ENTITY_PROPERTIES; }
}

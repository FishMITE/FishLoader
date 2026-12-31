package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.DamageSourcePredicate;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public record DamageSourceCondition(Optional<DamageSourcePredicate> predicate) implements LootItemCondition {
    public static final MapCodec<DamageSourceCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DamageSourcePredicate.CODEC.optionalFieldOf("predicate").forGetter(DamageSourceCondition::predicate)
    ).apply(i, DamageSourceCondition::new));

    public static LootItemCondition.Builder hasDamageSource(DamageSourcePredicate.Builder builder) {
        return () -> new DamageSourceCondition(Optional.of(builder.build()));
    }

    @Override
    public boolean test(LootContext context) {
        return Runtime.test(predicate, context);
    }

    private static final class Runtime {
        static boolean test(Optional<DamageSourcePredicate> predicate, LootContext context) {
            var source = context.getOptionalParameter(LootContextParams.DAMAGE_SOURCE);
            var origin = context.getOptionalParameter(LootContextParams.ORIGIN);
            if (source == null) return false;
            return predicate.isEmpty() || predicate.get().matches(context.getLevel(), origin, source, context.getResolver());
        }
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ORIGIN, LootContextParams.DAMAGE_SOURCE);
    }
    @Override public LootItemConditionType getType() { return LootRegistries.DAMAGE_SOURCE_PROPERTIES; }
}

package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record EntityHasScoreCondition(Map<String, IntRange> scores, LootContext.EntityTarget entityTarget)
        implements LootItemCondition {
    public static final MapCodec<EntityHasScoreCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.unboundedMap(Codec.STRING, IntRange.CODEC).fieldOf("scores").forGetter(EntityHasScoreCondition::scores),
            LootContext.EntityTarget.CODEC.fieldOf("entity").forGetter(EntityHasScoreCondition::entityTarget)
    ).apply(i, EntityHasScoreCondition::new));

    public EntityHasScoreCondition { scores = Map.copyOf(scores); }

    @Override
    public boolean test(LootContext context) {
        if (scores.isEmpty()) return true;
        return Runtime.test(scores, entityTarget, context);
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return Set.of(entityTarget.getParam()); }
    @Override public LootItemConditionType getType() { return LootRegistries.ENTITY_SCORES; }

    private static final class Runtime {
        static boolean test(Map<String, IntRange> scores, LootContext.EntityTarget target, LootContext context) {
            var entity = context.getOptionalParameter(target.getParam());
            var world = context.getLevel();
            if (entity == null || world == null) return false;
            var scoreboard = world.getScoreboard();
            if (scoreboard == null) return false;
            var holderScores = scoreboard.func_96510_d(entity.getEntityName());
            if (holderScores == null) return false;
            for (var entry : scores.entrySet()) {
                var objective = scoreboard.getObjective(entry.getKey());
                if (objective == null) return false;
                var score = (net.minecraft.Score) holderScores.get(objective);
                if (score == null || !entry.getValue().test(context, score.getScorePoints())) return false;
            }
            return true;
        }
    }
}

package net.minecraft.world.level.storage.loot.providers.number;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;

public record ScoreboardValue(ScoreTarget target, String score, float scale) implements NumberProvider {
    public record ScoreTarget(String kind, String name) {
        public static final Codec<ScoreTarget> CODEC = Codec.either(
                LootContext.EntityTarget.CODEC.xmap(t -> new ScoreTarget("context", t.getSerializedName()),
                        t -> LootContext.EntityTarget.fromName(t.name).getOrThrow()),
                RecordCodecBuilder.<ScoreTarget>create(i -> i.group(
                        Codec.STRING.fieldOf("type").forGetter(ScoreTarget::kind),
                        Codec.STRING.fieldOf("name").forGetter(ScoreTarget::name)
                ).apply(i, ScoreTarget::new))
        ).xmap(e -> e.map(v -> v, v -> v),
                t -> "context".equals(t.kind) ? Either.left(t) : Either.right(t));
    }

    public static final MapCodec<ScoreboardValue> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ScoreTarget.CODEC.fieldOf("target").forGetter(ScoreboardValue::target),
            Codec.STRING.fieldOf("score").forGetter(ScoreboardValue::score),
            Codec.FLOAT.optionalFieldOf("scale", 1.0F).forGetter(ScoreboardValue::scale)
    ).apply(i, ScoreboardValue::new));

    @Override public float getFloat(LootContext context) { return Runtime.getFloat(target, score, scale, context); }
    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        if ("context".equals(target.kind)) {
            var parsed = LootContext.EntityTarget.fromName(target.name);
            if (parsed.result().isPresent()) return Set.of(parsed.result().get().getParam());
        }
        return Set.of();
    }
    @Override public LootNumberProviderType getType() { return LootRegistries.SCORE; }

    private static final class Runtime {
        static float getFloat(ScoreTarget target, String scoreName, float scale, LootContext context) {
            var world = context.getLevel();
            if (world == null) return 0.0F;
            var scoreboard = world.getScoreboard();
            if (scoreboard == null) return 0.0F;
            var objective = scoreboard.getObjective(scoreName);
            if (objective == null) return 0.0F;
            String holder = resolveHolder(target, context);
            if (holder == null) return 0.0F;
            var scores = scoreboard.func_96510_d(holder);
            if (scores == null) return 0.0F;
            var score = (net.minecraft.Score) scores.get(objective);
            return score == null ? 0.0F : score.getScorePoints() * scale;
        }

        private static String resolveHolder(ScoreTarget target, LootContext context) {
            if ("fixed".equals(target.kind)) return target.name;
            if ("context".equals(target.kind)) {
                var entityTarget = LootContext.EntityTarget.fromName(target.name).result().orElse(null);
                if (entityTarget == null) return null;
                var entity = context.getOptionalParameter(entityTarget.getParam());
                return entity == null ? null : entity.getEntityName();
            }
            return null;
        }
    }
}

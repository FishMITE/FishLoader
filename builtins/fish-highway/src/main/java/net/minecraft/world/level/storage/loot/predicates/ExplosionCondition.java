package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.MapCodec;
import java.util.Set;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public final class ExplosionCondition implements LootItemCondition {
    private static final ExplosionCondition INSTANCE = new ExplosionCondition();
    public static final MapCodec<ExplosionCondition> CODEC = MapCodec.unit(INSTANCE);

    private ExplosionCondition() {}

    public static LootItemCondition.Builder survivesExplosion() { return () -> INSTANCE; }

    @Override
    public boolean test(LootContext context) {
        Float radius = context.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS);
        if (radius == null || radius <= 0.0F) return true;
        float chance = 1.0F / radius;
        return context.getRandom().nextFloat() <= chance;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.EXPLOSION_RADIUS); }
    @Override public LootItemConditionType getType() { return LootRegistries.SURVIVES_EXPLOSION; }
}

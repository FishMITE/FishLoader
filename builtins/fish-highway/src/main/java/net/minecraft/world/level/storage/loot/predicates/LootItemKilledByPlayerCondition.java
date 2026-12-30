package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.MapCodec;
import java.util.Set;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public final class LootItemKilledByPlayerCondition implements LootItemCondition {
    private static final LootItemKilledByPlayerCondition INSTANCE = new LootItemKilledByPlayerCondition();
    public static final MapCodec<LootItemKilledByPlayerCondition> CODEC = MapCodec.unit(INSTANCE);

    private LootItemKilledByPlayerCondition() {}

    public static LootItemCondition.Builder killedByPlayer() { return () -> INSTANCE; }

    @Override public boolean test(LootContext context) { return context.hasParameter(LootContextParams.LAST_DAMAGE_PLAYER); }
    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.LAST_DAMAGE_PLAYER); }
    @Override public LootItemConditionType getType() { return LootRegistries.KILLED_BY_PLAYER; }
}

package net.neoforged.neoforge.common.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

public record LootTableIdCondition(Identifier targetLootTableId) implements LootItemCondition {
    public static final MapCodec<LootTableIdCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("loot_table_id").forGetter(LootTableIdCondition::targetLootTableId)
    ).apply(i, LootTableIdCondition::new));

    public static LootItemCondition.Builder builder(Identifier targetLootTableId) {
        return () -> new LootTableIdCondition(targetLootTableId);
    }

    @Override
    public boolean test(LootContext context) {
        return targetLootTableId.equals(context.getQueriedLootTableId());
    }

    @Override public LootItemConditionType getType() { return LootRegistries.NEOFORGE_LOOT_TABLE_ID; }
}

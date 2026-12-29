package net.minecraft.data.loot;

import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.conditions.ICondition;

@FunctionalInterface
public interface LootTableSubProvider {
    void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output);

    default LootTableSubProvider withConditions(ICondition... conditions) {
        var copy = List.of(conditions);
        var delegate = this;
        return new ConditionalSubProvider(delegate, copy);
    }

    final class ConditionalSubProvider implements LootTableSubProvider, LootTableProvider.ConditionalAware {
        private final LootTableSubProvider delegate;
        private final List<ICondition> conditions;

        ConditionalSubProvider(LootTableSubProvider delegate, List<ICondition> conditions) {
            this.delegate = delegate;
            this.conditions = conditions;
        }

        @Override
        public void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output) {
            delegate.generate(output);
        }

        @Override
        public void generateConditional(LootTableProvider.ConditionalConsumer output) {
            if (delegate instanceof LootTableProvider.ConditionalAware aware) {
                aware.generateConditional((key, builder, extra) -> {
                    var combined = new java.util.ArrayList<>(conditions);
                    combined.addAll(extra);
                    output.accept(key, builder, combined);
                });
            } else {
                delegate.generate((key, builder) -> output.accept(key, builder, conditions));
            }
        }
    }
}

package net.minecraft.data.loot;

import java.util.function.BiConsumer;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ConditionalOutput;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;

@FunctionalInterface
public interface LootTableSubProvider {
    void generate(BiConsumer<Identifier,LootDefinition> output);

    default LootTableSubProvider withConditions(ICondition... conditions) {
        var copy = conditions.clone();
        return output -> generate(ConditionalOutput.withConditions(output, copy));
    }
}

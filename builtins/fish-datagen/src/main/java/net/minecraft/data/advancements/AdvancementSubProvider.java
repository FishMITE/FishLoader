package net.minecraft.data.advancements;

import java.util.function.BiConsumer;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ConditionalOutput;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;

@FunctionalInterface
public interface AdvancementSubProvider {
    void generate(BiConsumer<Identifier, AdvancementDefinition> output);

    default AdvancementSubProvider withConditions(ICondition... conditions) {
        var copy = conditions.clone();
        return output -> generate(ConditionalOutput.withConditions(output, copy));
    }
}

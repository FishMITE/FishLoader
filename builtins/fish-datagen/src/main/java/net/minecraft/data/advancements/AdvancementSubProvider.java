package net.minecraft.data.advancements;

import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;

@FunctionalInterface
public interface AdvancementSubProvider {
    void generate(BiConsumer<Identifier, AdvancementDefinition> output);
}

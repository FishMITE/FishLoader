package net.minecraft.data.loot;

import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;

@FunctionalInterface
public interface LootTableSubProvider {
    void generate(BiConsumer<Identifier,LootDefinition> output);
}

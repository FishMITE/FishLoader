package net.minecraft.data.loot;

import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;

public abstract class BlockLootSubProvider implements LootTableSubProvider {
    protected abstract void generate();

    private BiConsumer<Identifier,LootDefinition> output;

    protected final void add(Identifier target, LootDefinition table) {
        output.accept(Identifier.fromNamespaceAndPath(target.getNamespace(), "blocks/" + target.getPath()),table);
    }

    @Override public final void generate(BiConsumer<Identifier,LootDefinition> output) {
        this.output = output;
        try { generate(); }
        finally { this.output = null; }
    }
}

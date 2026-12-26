package net.minecraft.data.loot;

import java.util.function.BiConsumer;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ConditionalOutput;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;

public abstract class EntityLootSubProvider implements LootTableSubProvider {
    protected abstract void generate();

    private BiConsumer<Identifier,LootDefinition> output;

    protected final void add(Identifier target, LootDefinition table) {
        add(target, table, new ICondition[0]);
    }

    protected final void add(Identifier target, LootDefinition table, ICondition... conditions) {
        ConditionalOutput.withConditions(output, conditions).accept(Identifier.fromNamespaceAndPath(target.getNamespace(), "entities/" + target.getPath()),table);
    }

    @Override public final void generate(BiConsumer<Identifier,LootDefinition> output) {
        this.output = output;
        try { generate(); }
        finally { this.output = null; }
    }
}

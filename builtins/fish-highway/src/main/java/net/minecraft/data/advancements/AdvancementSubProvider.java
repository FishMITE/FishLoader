package net.minecraft.data.advancements;

import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;
import net.minecraft.data.worldgen.BootstrapContext;

public abstract class AdvancementSubProvider {
    protected final BootstrapContext<AdvancementDefinition> output;

    protected AdvancementSubProvider(BootstrapContext<AdvancementDefinition> output) {
        this.output = output;
    }

    public abstract void generate();

    @FunctionalInterface
    public interface Factory {
        AdvancementSubProvider create(BootstrapContext<AdvancementDefinition> output);
    }
}

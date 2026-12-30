package net.minecraft.data.advancements;

import java.util.List;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.data.worldgen.BootstrapContext;

public class AdvancementProvider implements SingleRegistryBootstrap<AdvancementDefinition> {
    private final List<AdvancementSubProvider.Factory> subProviders;

    public AdvancementProvider(List<AdvancementSubProvider.Factory> subProviders) {
        this.subProviders = subProviders;
    }

    @Override
    public void run(BootstrapContext<AdvancementDefinition> output) {
        for (AdvancementSubProvider.Factory subProvider : this.subProviders) {
            subProvider.create(output).generate();
        }
    }
}

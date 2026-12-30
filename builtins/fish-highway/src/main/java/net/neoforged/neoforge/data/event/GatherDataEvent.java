package net.neoforged.neoforge.data.event;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Objects;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.fml.ModContainer;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.*;
import org.moddedmite.fishloader.builtin.highway.game.datagen.RegistryGathererState;

public abstract sealed class GatherDataEvent extends net.neoforged.bus.api.Event
        implements net.neoforged.fml.event.IModBusEvent, PackGatherer.WithRegistries
        permits GatherDataEvent.Server, GatherDataEvent.Client {
    private final DataGenerator generator;
    private final String modId;
    private final String scope;
    private final PackOutput output;
    private final CompletableFuture<HolderLookup.Provider> lookup;
    private final DataGeneratorConfig config;
    private final ModContainer modContainer;
    private int packCounter;

    protected GatherDataEvent(DataGenerator generator, String modId, String scope, PackOutput output,
                              DataGeneratorConfig config, ModContainer modContainer) {
        this.generator = Objects.requireNonNull(generator, "generator");
        this.modId = Objects.requireNonNull(modId, "modId");
        this.scope = Objects.requireNonNull(scope, "scope");
        this.output = Objects.requireNonNull(output, "output");
        this.config = Objects.requireNonNull(config);
        this.lookup = config.worldLookupProvider;
        this.modContainer = Objects.requireNonNull(modContainer);
    }

    public DataGenerator getGenerator() { return generator; }
    public String getModId() { return modId; }
    public ModContainer getModContainer() { return modContainer; }
    public Collection<Path> getInputs() { return config.getInputs(); }
    public boolean includeDev() { return config.dev; }
    public boolean includeReports() { return config.reports; }
    public boolean validate() { return config.validate; }
    public ResourceManager getResourceManager(PackType type) {
        return config.getResourceManager(type);
    }

    @Override
    public CompletableFuture<HolderLookup.Provider> registries() { return lookup; }

    @Override
    public <T extends DataProvider> T addProvider(DataProvider.Factory<T> factory) {
        return generator.getPackGenerator(true, scope, output).addProvider(factory);
    }

    public PackGatherer.WithRegistries subpack(String path) {
        return subpack(new PackOutput(output.getOutputFolder().resolve(path)).withModId(modId));
    }

    public PackGatherer.WithRegistries subpack(PackOutput output) {
        return new SubpackGatherer(nextPack(output), lookup);
    }

    public PackGatherer.WithRegistries subpack(String path, Consumer<DatapackRegistryGatherer> gatherer) {
        return subpack(new PackOutput(output.getOutputFolder().resolve(path)).withModId(modId), gatherer);
    }

    public PackGatherer.WithRegistries subpack(PackOutput output, Consumer<DatapackRegistryGatherer> gatherer) {
        var pack = nextPack(output);
        var state = new RegistryGathererState();
        gatherer.accept(state.view(modId));
        var subLookup = lookup.thenApply(state::build);
        if (state.hasEntries(modId)) pack.addProvider(out -> state.createProvider(modId, out, subLookup));
        return new SubpackGatherer(pack, subLookup);
    }

    private DataGenerator.PackGenerator nextPack(PackOutput output) {
        return generator.getPackGenerator(true, scope + "/subpack[" + (packCounter++) + "]", output.withModId(modId));
    }

    private record SubpackGatherer(DataGenerator.PackGenerator pack,
                                   CompletableFuture<HolderLookup.Provider> registries) implements PackGatherer.WithRegistries {
        @Override
        public <T extends DataProvider> T addProvider(DataProvider.Factory<T> factory) {
            return pack.addProvider(factory);
        }
    }

    public static final class Server extends GatherDataEvent {
        public Server(ModContainer container, DataGenerator generator, String mod, PackOutput output, DataGeneratorConfig config) {
            super(generator, mod, mod + "/server", output, config, container);
        }
    }

    public static final class Client extends GatherDataEvent {
        public Client(ModContainer container, DataGenerator generator, String mod, PackOutput output, DataGeneratorConfig config) {
            super(generator, mod, mod + "/client", output, config, container);
        }
    }
}

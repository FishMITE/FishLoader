package net.neoforged.neoforge.data.event;

import java.nio.file.Path;
import java.util.Objects;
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
    private final boolean validate;
    private int packCounter;

    protected GatherDataEvent(DataGenerator generator, String modId, String scope, PackOutput output,
                              HolderLookup.Provider lookup, boolean validate) {
        this.generator = Objects.requireNonNull(generator, "generator");
        this.modId = Objects.requireNonNull(modId, "modId");
        this.scope = Objects.requireNonNull(scope, "scope");
        this.output = Objects.requireNonNull(output, "output");
        this.lookup = CompletableFuture.completedFuture(Objects.requireNonNull(lookup, "lookup"));
        this.validate = validate;
    }

    public DataGenerator getGenerator() { return generator; }
    public String getModId() { return modId; }
    public boolean validate() { return validate; }

    @Override
    public CompletableFuture<HolderLookup.Provider> registries() { return lookup; }

    @Override
    public <T extends DataProvider> T addProvider(DataProvider.Factory<T> factory) {
        return generator.addProvider(scope, factory.create(output));
    }

    public PackGatherer.WithRegistries subpack(String relativePath) {
        var subOutput = output.subpack(relativePath);
        var prefix = Path.of(relativePath).normalize();
        var subScope = scope + "/subpack[" + (packCounter++) + "]";
        return new SubpackGatherer(generator, subScope, prefix, subOutput, lookup);
    }

    public PackGatherer.WithRegistries subpack(String relativePath, Consumer<DatapackRegistryGatherer> gatherer) {
        Objects.requireNonNull(gatherer, "gatherer");
        var subOutput = output.subpack(relativePath);
        var prefix = Path.of(relativePath).normalize();
        var subScope = scope + "/subpack[" + (packCounter++) + "]";
        var state = new RegistryGathererState();
        gatherer.accept(state.view(modId));
        var subLookup = lookup.thenApply(state::build);
        if (state.hasEntries(modId)) {
            generator.addProvider(subScope, prefix, state.createProvider(modId, subOutput, subLookup));
        }
        return new SubpackGatherer(generator, subScope, prefix, subOutput, subLookup);
    }

    private record SubpackGatherer(DataGenerator generator, String scope, Path prefix, PackOutput output,
                                   CompletableFuture<HolderLookup.Provider> registries) implements PackGatherer.WithRegistries {
        @Override
        public <T extends DataProvider> T addProvider(DataProvider.Factory<T> factory) {
            return generator.addProvider(scope, prefix, factory.create(output));
        }
    }

    public static final class Server extends GatherDataEvent {
        public Server(DataGenerator generator, String mod, PackOutput output, HolderLookup.Provider lookup, boolean validate) {
            super(generator, mod, mod + "/server", output, lookup, validate);
        }
        public Server(DataGenerator generator, String mod, HolderLookup.Provider lookup) {
            this(generator, mod, new PackOutput(generator.getPackOutput().root(), mod), lookup, false);
        }
    }

    public static final class Client extends GatherDataEvent {
        public Client(DataGenerator generator, String mod, PackOutput output, HolderLookup.Provider lookup, boolean validate) {
            super(generator, mod, mod + "/client", output, lookup, validate);
        }
        public Client(DataGenerator generator, String mod, HolderLookup.Provider lookup) {
            this(generator, mod, new PackOutput(generator.getPackOutput().root(), mod), lookup, false);
        }
    }
}

package net.neoforged.neoforge.data.event;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.*;

public abstract class GatherDataEvent extends net.neoforged.bus.api.Event implements net.neoforged.fml.event.IModBusEvent {
    private final DataGenerator generator;
    private final String scope;
    private final CompletableFuture<HolderLookup.Provider> lookup;
    protected GatherDataEvent(DataGenerator generator,String scope,HolderLookup.Provider lookup) {
        this.generator = generator;
        this.scope = scope;
        this.lookup = CompletableFuture.completedFuture(lookup);
    }
    public DataGenerator getGenerator() { return generator; }
    public CompletableFuture<HolderLookup.Provider> getLookupProvider() { return lookup; }
    public <T extends DataProvider> T createProvider(Function<PackOutput,T> factory) {
        return generator.addProvider(scope,factory.apply(generator.getPackOutput()));
    }
    public static final class Server extends GatherDataEvent {
        public Server(DataGenerator generator,String mod,HolderLookup.Provider lookup) { super(generator,mod+"/server",lookup); }
    }
    public static final class Client extends GatherDataEvent {
        public Client(DataGenerator generator,String mod,HolderLookup.Provider lookup) { super(generator,mod+"/client",lookup); }
    }
}

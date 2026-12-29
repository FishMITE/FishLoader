package net.neoforged.neoforge.registries;

import java.util.*;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public final class RegistryManager {
    private RegistryManager() {}

    private static final Set<Registry<?>> pending =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean closed;
    private static volatile Map<Identifier, RegistrySnapshot> frozen = Map.of();
    private static volatile SequencedSet<Identifier> registrationOrder = Collections.unmodifiableSequencedSet(new LinkedHashSet<>());

    public static void capture(List<Registry<?>> registries) {
        var snapshots = new TreeMap<Identifier, RegistrySnapshot>();
        var order = new LinkedHashSet<Identifier>();
        for (var registry : registries) {
            var name = registry.key().identifier();
            order.add(name);
            if (registry instanceof MappedRegistry<?> mapped && mapped.usesSnapshot())
                snapshots.put(name, RegistrySnapshot.capture(mapped));
        }
        registrationOrder = Collections.unmodifiableSequencedSet(order);
        frozen = Collections.unmodifiableMap(snapshots);
    }

    public static Map<Identifier, RegistrySnapshot> getFrozenSnapshot() { return frozen; }
    public static SequencedSet<Identifier> getRegistrationOrder() { return registrationOrder; }

    static synchronized void track(Registry<?> registry) {
        if (closed) throw new IllegalStateException("Late registry " + registry.key());
        pending.add(registry);
    }

    public static synchronized void finishRegistration(Collection<Registry<?>> registered) {
        pending.removeAll(registered);
        if (!pending.isEmpty()) throw new IllegalStateException("Missing NewRegistryEvent registration: "
                + pending.stream().map(Registry::key).toList());
        closed = true;
    }

    /** Current connection's registry view, or the local startup registries when disconnected. */
    public static net.minecraft.core.HolderLookup.Provider clientRegistries() {
        return org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.clientRegistries();
    }

    @SuppressWarnings("unchecked")
    public static <R> DataMapType<R, ?> getDataMap(ResourceKey<? extends Registry<R>> registry, Identifier id) {
        return (DataMapType<R, ?>) getDataMaps().getOrDefault(registry, Map.of()).get(id);
    }

    public static Map<ResourceKey<Registry<?>>, Map<Identifier, DataMapType<?, ?>>> getDataMaps() {
        return RegistryBootstrap.dataMaps();
    }
}

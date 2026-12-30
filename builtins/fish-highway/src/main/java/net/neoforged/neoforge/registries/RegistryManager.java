package net.neoforged.neoforge.registries;

import java.util.*;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public class RegistryManager {
    public static final RegistryManager INSTANCE = new RegistryManager();

    private List<Registry<?>> commonRegistries;
    private final List<Registry<?>> registries = new ArrayList<>();

    protected RegistryManager() {}

    public void postNewRegistryEvent() {
        commonRegistries = RegistryBootstrap.createRegistries();
        registries.addAll(commonRegistries);
        var order = new LinkedHashSet<Identifier>();
        commonRegistries.forEach(registry -> order.add(registry.key().identifier()));
        registrationOrder = Collections.unmodifiableSequencedSet(order);
    }

    protected final void registerClientRegistries(Registry<? extends Registry<?>> root) {
        List<Registry<?>> tables = new ArrayList<>();
        root.forEach(tables::add);
        registries.addAll(tables);
        RegistryBootstrap.bindClientRegistries(tables);
    }

    public void postRegisterEvents() {
        RegistryBootstrap.beginRegistration(registries);
        commonRegistries.forEach(RegistryManager::postRegisterEvent);
        RegistryBootstrap.freezeCommonRegistries();
        commonRegistries.forEach(RegistryManager::validateDefault);
        snapshotSyncedRegistries();
    }

    protected static void validateDefault(Registry<?> registry) {
        if (registry instanceof DefaultedRegistry<?> defaulted && defaulted.getAny().isEmpty()) {
            throw new IllegalStateException("Missing default " + defaulted.getDefaultKey() + " in " + registry.key());
        }
    }

    protected static void postRegisterEvent(Registry<?> registry) {
        var event = new RegisterEvent(registry);
        org.moddedmite.fishloader.api.event.ModEvents.broadcast(() -> event);
    }

    protected String getNewRegistryEventNames() {
        return "NewRegistryEvent";
    }

    public static Map<Block, Item> getBlockItemMap() {
        return NeoForgeRegistryCallbacks.ItemCallbacks.BLOCK_TO_ITEM_MAP;
    }

    private static final Set<Registry<?>> pending =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean closed;
    private static volatile Map<Identifier, RegistrySnapshot> frozen = Map.of();
    private static volatile SequencedSet<Identifier> registrationOrder = Collections.unmodifiableSequencedSet(new LinkedHashSet<>());

    private void snapshotSyncedRegistries() {
        var snapshots = new TreeMap<Identifier, RegistrySnapshot>();
        for (var registry : commonRegistries) {
            if (registry instanceof MappedRegistry<?> mapped && mapped.usesSnapshot())
                snapshots.put(registry.key().identifier(), RegistrySnapshot.capture(mapped));
        }
        frozen = Collections.unmodifiableMap(snapshots);
    }

    public static Map<Identifier, RegistrySnapshot> getFrozenSnapshot() { return frozen; }
    public static SequencedSet<Identifier> getRegistrationOrder() { return registrationOrder; }

    static synchronized void track(Registry<?> registry) {
        if (closed) throw new IllegalStateException("Late registry " + registry.key());
        pending.add(registry);
    }

    public final void validateRegistries() {
        synchronized (RegistryManager.class) {
            if (closed || commonRegistries == null) throw new IllegalStateException("Invalid registry validation phase");
            pending.removeAll(registries);
            if (!pending.isEmpty()) throw new IllegalStateException("Missing " + getNewRegistryEventNames() + " registration: "
                    + pending.stream().map(Registry::key).toList());
            closed = true;
        }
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

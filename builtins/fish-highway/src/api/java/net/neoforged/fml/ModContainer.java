package net.neoforged.fml;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class ModContainer {
    // Containers are lightweight views. The extension belongs to the mod, not the view.
    private record Key(String id, Class<? extends IExtensionPoint> type) {}
    private static final ConcurrentHashMap<Key, Supplier<?>> extensions = new ConcurrentHashMap<>();

    private final String id;
    public ModContainer(String id) { ModEvents.get(id); this.id = id; }
    public String getModId() { return id; }
    public IEventBus getEventBus() { return ModEvents.get(id); }

    public List<ModConfig> getConfigs() { return ModConfig.forMod(id); }

    public <T extends IExtensionPoint> void registerExtensionPoint(Class<T> type, Supplier<? extends T> factory) {
        Objects.requireNonNull(factory);
        var key = new Key(id, Objects.requireNonNull(type));
        Supplier<T> lazy = new Supplier<>() {
            private T instance;
            @Override public synchronized T get() {
                if (instance == null) instance = type.cast(Objects.requireNonNull(factory.get()));
                return instance;
            }
        };
        if (extensions.putIfAbsent(key, lazy) != null)
            throw new IllegalStateException("Duplicate extension " + type.getName() + " for " + id);
    }

    public boolean hasExtensionPoint(Class<? extends IExtensionPoint> type) {
        return extensions.containsKey(new Key(id, type));
    }

    public <T extends IExtensionPoint> Optional<T> getCustomExtension(Class<T> type) {
        var factory = extensions.get(new Key(id, type));
        return factory == null ? Optional.empty() : Optional.of(type.cast(factory.get()));
    }

    public void registerConfig(ModConfig.Type type, ModConfigSpec spec) {
        registerConfig(type, spec, id + "-" + type.name().toLowerCase(java.util.Locale.ROOT) + ".json");
    }
    public void registerConfig(ModConfig.Type type, ModConfigSpec spec, String name) {
        ModConfig.register(this, type, spec, name);
    }
}

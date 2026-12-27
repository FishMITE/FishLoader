package net.neoforged.fml;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class ModContainer {
    private final String id;
    public ModContainer(String id) { ModEvents.get(id); this.id = id; }
    public String getModId() { return id; }
    public IEventBus getEventBus() { return ModEvents.get(id); }
    public void registerConfig(ModConfig.Type type, ModConfigSpec spec) {
        registerConfig(type, spec, id + "-" + type.name().toLowerCase(java.util.Locale.ROOT) + ".json");
    }
    public void registerConfig(ModConfig.Type type, ModConfigSpec spec, String name) {
        ModConfig.register(this, type, spec, name);
    }
}

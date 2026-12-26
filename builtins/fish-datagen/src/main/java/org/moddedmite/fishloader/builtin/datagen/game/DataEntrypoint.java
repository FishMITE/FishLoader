package org.moddedmite.fishloader.builtin.datagen.game;

import net.minecraft.core.RegistrySetBuilder;
import net.neoforged.neoforge.data.event.GatherDataEvent;

public interface DataEntrypoint {
    String modId();
    default void registerDataListeners(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(GatherDataEvent.Server.class, this::gatherData);
        bus.addListener(GatherDataEvent.Client.class, this::gatherData);
    }
    default void bootstrap(RegistrySetBuilder builder) {}
    default void gatherData(GatherDataEvent.Server event) {}
    default void gatherData(GatherDataEvent.Client event) {}
}

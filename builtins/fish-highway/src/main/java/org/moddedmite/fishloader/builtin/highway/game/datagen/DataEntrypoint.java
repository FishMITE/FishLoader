package org.moddedmite.fishloader.builtin.highway.game.datagen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;

public interface DataEntrypoint {
    String modId();

    /** Loader owner when the generated resource namespace differs from the mod ID. */
    default String modContainerId() { return modId(); }

    default void registerDataListeners(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(GatherDataRegistryEntriesEvent.class, this::gatherRegistryEntries);
        bus.addListener(GatherDataEvent.Server.class, this::gatherData);
        bus.addListener(GatherDataEvent.Client.class, this::gatherData);
    }

    default void registerConditions(Registry<MapCodec<? extends ICondition>> registry) {}
    default void gatherRegistryEntries(GatherDataRegistryEntriesEvent event) {}
    default void gatherData(GatherDataEvent.Server event) {}
    default void gatherData(GatherDataEvent.Client event) {}
}

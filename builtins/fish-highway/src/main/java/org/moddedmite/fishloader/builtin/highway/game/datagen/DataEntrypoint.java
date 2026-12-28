package org.moddedmite.fishloader.builtin.highway.game.datagen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrySetBuilder;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.data.event.GatherDataEvent;

public interface DataEntrypoint {
    String modId();
    default void registerDataListeners(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(GatherDataEvent.Server.class, this::gatherData);
        bus.addListener(GatherDataEvent.Client.class, this::gatherData);
    }
    default void registerConditions(Registry<MapCodec<? extends ICondition>> registry) {}
    default void bootstrap(RegistrySetBuilder builder) {}
    default void gatherData(GatherDataEvent.Server event) {}
    default void gatherData(GatherDataEvent.Client event) {}
}

package org.moddedmite.fishloader.builtin.datagen.game;

import net.minecraft.core.RegistrySetBuilder;
import net.neoforged.neoforge.data.event.GatherDataEvent;

public interface DataEntrypoint {
    String modId();
    default void bootstrap(RegistrySetBuilder builder) {}
    default void gatherData(GatherDataEvent.Server event) {}
    default void gatherData(GatherDataEvent.Client event) {}
}

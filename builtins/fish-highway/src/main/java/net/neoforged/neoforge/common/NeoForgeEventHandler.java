package net.neoforged.neoforge.common;

import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.resource.NeoForgeReloadListeners;

public final class NeoForgeEventHandler {
    public void tagsUpdated(TagsUpdatedEvent.ServerDataLoad event) {
        event.getServerResources().getListener(NeoForgeReloadListeners.DATA_MAPS_KEY).apply(event.getRegistries());
    }
}

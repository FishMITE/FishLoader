package net.neoforged.neoforge.common;

import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.server.command.NeoForgeCommand;
import net.neoforged.neoforge.resource.NeoForgeReloadListeners;

public final class NeoForgeEventHandler {
    public void onCommandsRegister(RegisterCommandsEvent event) {
        NeoForgeCommand.register(event.getDispatcher());
    }

    public void tagsUpdated(TagsUpdatedEvent.ServerDataLoad event) {
        event.getServerResources().getListener(NeoForgeReloadListeners.DATA_MAPS_KEY).apply(event.getRegistries());
    }
}

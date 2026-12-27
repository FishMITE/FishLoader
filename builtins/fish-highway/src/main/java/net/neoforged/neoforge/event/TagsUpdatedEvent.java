package net.neoforged.neoforge.event;

import net.minecraft.core.HolderLookup;
import net.minecraft.server.ReloadableServerResources;
import net.neoforged.bus.api.Event;

/** Posted after all server tags and static data maps have been committed together. */
public sealed class TagsUpdatedEvent extends Event {
    private final HolderLookup.Provider registries;

    private TagsUpdatedEvent(HolderLookup.Provider registries) { this.registries = registries; }
    public HolderLookup.Provider getRegistries() { return registries; }
    public boolean shouldUpdateStaticData() { return true; }

    public static final class ClientPacketReceived extends TagsUpdatedEvent {
        public ClientPacketReceived(HolderLookup.Provider registries) { super(registries); }
    }

    public static final class ServerDataLoad extends TagsUpdatedEvent {
        private final ReloadableServerResources resources;

        public ServerDataLoad(HolderLookup.Provider registries, ReloadableServerResources resources) {
            super(registries);
            this.resources = resources;
        }

        /** Null when the process baseline is restored on server shutdown. */
        public ReloadableServerResources getServerResources() { return resources; }
    }
}

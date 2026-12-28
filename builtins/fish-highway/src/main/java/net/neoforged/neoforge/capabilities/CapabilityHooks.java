package net.neoforged.neoforge.capabilities;

import org.moddedmite.fishloader.api.event.ModEvents;

public final class CapabilityHooks {
    private static boolean initialized;

    private CapabilityHooks() {}

    public static synchronized void init() {
        if (initialized) throw new IllegalStateException("Capabilities already initialized");
        initialized = true;
        var event = new RegisterCapabilitiesEvent();
        try {
            event.forMod("fish-highway").setProxyable(Capabilities.Item.BLOCK);
            event.setProxyable(Capabilities.Energy.BLOCK);
            event.setProxyable(Capabilities.Fluid.BLOCK);
            ModEvents.broadcastWithOwner(event::forMod);
            org.moddedmite.fishloader.builtin.highway.game.transfer.InventoryTransfers.register(event.forMod("fish-highway"));
            net.neoforged.neoforge.transfer.fluid.BucketResourceHandler.register(event);
            event.report.install();
        } finally {
            event.close();
        }
    }
}

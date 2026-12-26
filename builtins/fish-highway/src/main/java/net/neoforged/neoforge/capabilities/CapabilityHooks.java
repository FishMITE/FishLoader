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
            ModEvents.broadcastWithOwner(event::forMod);
            event.report.install();
        } finally {
            event.close();
        }
    }
}

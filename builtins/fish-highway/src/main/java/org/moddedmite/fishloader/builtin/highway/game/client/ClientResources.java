package org.moddedmite.fishloader.builtin.highway.game.client;

import net.minecraft.server.packs.resources.ResourceManager;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackSource;

public final class ClientResources {
    private ClientResources() {}

    public static ResourceManager of(net.minecraft.ResourceManager manager) {
        return ((ClientPackSource) manager).fishloader$clientResources();
    }
}

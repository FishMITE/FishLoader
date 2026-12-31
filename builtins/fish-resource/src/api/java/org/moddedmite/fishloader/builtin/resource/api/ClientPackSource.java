package org.moddedmite.fishloader.builtin.resource.api;

import net.minecraft.server.packs.resources.ResourceManager;

/** Borrowed view of the packs currently mounted on the R196 client. */
public interface ClientPackSource {
    ResourceManager fishloader$clientResources();
}

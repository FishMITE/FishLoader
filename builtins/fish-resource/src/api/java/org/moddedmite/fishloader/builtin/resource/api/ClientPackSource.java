package org.moddedmite.fishloader.builtin.resource.api;

import java.util.List;
import java.util.function.Function;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ResourceManager;

/** Keeps the client view on its native manager. The loader cannot construct Highway's implementation. */
public interface ClientPackSource {
    ResourceManager fishloader$clientResources(Function<List<PackResources>, ResourceManager> factory);
}

package net.minecraft.server.packs.resources;

import java.io.IOException;

/** Fish runs each listener synchronously on the server thread before publishing the new data. */
@FunctionalInterface
public interface PreparableReloadListener {
    void reload(ResourceManager resources) throws IOException;
}

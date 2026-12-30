package net.neoforged.neoforge.registries;

import java.io.IOException;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;

public class DataMapLoader extends net.neoforged.neoforge.resource.ContextAwareReloadListener {
    public static final String PATH = "data_maps";

    private PreparableReloadListener prepare;
    private java.util.function.Consumer<net.minecraft.core.RegistryAccess> commit;

    public DataMapLoader(PreparableReloadListener prepare, java.util.function.Consumer<net.minecraft.core.RegistryAccess> commit) {
        this.prepare = prepare;
        this.commit = commit;
    }

    @Override public void reload(ResourceManager resources) throws IOException {
        try { prepare.reload(resources); }
        finally { prepare = null; }
    }

    public void apply(net.minecraft.core.RegistryAccess registries) {
        var action = commit;
        commit = null;
        action.accept(registries);
    }

    public static String getFolderLocation(Identifier registry) {
        return registry.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
                ? registry.getPath() : registry.getNamespace() + "/" + registry.getPath();
    }

    /** Rebuild static maps on the game thread using the active pack order and committed tags. */
    public static void reload() throws IOException { HighwayResourceReload.reload(); }
}

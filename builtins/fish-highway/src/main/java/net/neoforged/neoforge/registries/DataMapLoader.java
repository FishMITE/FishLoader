package net.neoforged.neoforge.registries;

import java.io.IOException;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

public final class DataMapLoader {
    public static final String PATH = "data_maps";

    private DataMapLoader() {}

    public static String getFolderLocation(Identifier registry) {
        return registry.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
                ? registry.getPath() : registry.getNamespace() + "/" + registry.getPath();
    }

    /** Rebuild static maps on the game thread using the active pack order and committed tags. */
    public static void reload() throws IOException { HighwayResourceReload.reload(); }
}

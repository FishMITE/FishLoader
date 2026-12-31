package org.moddedmite.fishloader.builtin.highway.game.reload;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.mixin.ServerTranslationAccess;
import org.moddedmite.fishloader.builtin.resource.api.LanguageFile;

/** R196's dedicated StringTranslate instance owns the native MITE and en_US defaults. */
final class ServerLanguages {
    private final Map<String, String> replaced = new HashMap<>();

    Map<String, String> loadModLanguages(ResourceManager resources) {
        // As in LanguageHook, this view borrows the selected packs from the server.
        var assets = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, resources.listPacks().toList());
        var translations = new HashMap<String, String>();
        for (var namespace : assets.getNamespaces()) {
            LanguageFile.appendFrom(assets, namespace, "en_us", (resource, entries) -> translations.putAll(entries));
        }
        return Map.copyOf(translations);
    }

    void publish(Map<String, String> translations) {
        var instance = ServerTranslationAccess.highway$instance();
        synchronized (instance) {
            var table = ((ServerTranslationAccess) instance).highway$translations();
            replaced.forEach((key, original) -> {
                if (original == null) table.remove(key);
                else table.put(key, original);
            });
            replaced.clear();
            translations.forEach((key, value) -> replaced.put(key, table.put(key, value)));
        }
    }
}

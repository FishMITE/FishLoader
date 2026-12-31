package org.moddedmite.fishloader.builtin.resource.game.language;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.KnownPack;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.mite.api.LanguageReloadListener;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackSource;
import org.moddedmite.fishloader.builtin.resource.api.LanguageFile;

/** R196 Locale bridge. The native manager supplies en_US, the selected locale and MITE in order. */
public final class LanguageLoader {
    private LanguageLoader() {}

    public static void load(net.minecraft.ResourceManager manager, List<String> languages, Map<String, String> translations) {
        var resources = ((ClientPackSource) manager).fishloader$clientResources();
        var packs = resources.listPacks().toList();
        var next = new HashMap<String, String>();
        String enhanced = null;
        for (String language : languages) {
            String code = language.toLowerCase(Locale.ROOT);
            if ("mite".equals(code) && languages.stream().anyMatch("zh_CN"::equalsIgnoreCase))
                enhanced = next.get("performance.enhanced");
            if ("zh_cn".equals(code)) loadVideoFallback(next);
            FishLoader.invokeEntrypoints("languageReload", LanguageReloadListener.class, listener -> listener.reload(next, language));

            // Merge formats within each layer so a higher .lang can override lower JSON.
            for (String namespace : resources.getNamespaces()) {
                var layers = new IdentityHashMap<PackResources, Map<String, String>>();
                var id = Identifier.tryBuild(namespace, "lang/" + code + ".lang");
                if (id == null) continue;
                for (var resource : resources.getResourceStack(id)) {
                    try (var reader = resource.openAsReader()) {
                        layers.computeIfAbsent(resource.source(), ignored -> new HashMap<>()).putAll(readLegacy(reader));
                    } catch (IOException | RuntimeException ex) {
                        FishLoader.LOGGER.warn("Cannot load {} from {}", id, resource.sourcePackId(), ex);
                    }
                }
                LanguageFile.appendFrom(resources, namespace, code, (resource, entries) -> {
                    boolean vanilla = resource.knownPackInfo().map(KnownPack::isVanilla).orElse(false);
                    var layer = layers.computeIfAbsent(resource.source(), ignored -> new HashMap<>());
                    entries.forEach((key, value) -> {
                        if (!vanilla && (key.startsWith("menu.custom_options") || key.startsWith("menu.custom_screen_info")))
                            FishLoader.LOGGER.warn("Rejected protected language key {} from {}", key, resource.sourcePackId());
                        else layer.put(key, value);
                    });
                });
                if (!layers.isEmpty()) {
                    for (var pack : packs) {
                        var layer = layers.get(pack);
                        if (layer != null) next.putAll(layer);
                    }
                }
            }
        }
        if (enhanced != null) next.replace("performance.enhanced", "Enhanced", enhanced);
        translations.clear();
        translations.putAll(next);
    }

    private static void loadVideoFallback(Map<String, String> translations) {
        try (var input = LanguageLoader.class.getResourceAsStream("/net/xiaoyu233/fml/video/zh_CN.lang")) {
            if (input != null) translations.putAll(readLegacy(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))));
        } catch (IOException ex) {
            FishLoader.LOGGER.warn("Cannot load fallback video translations", ex);
        }
    }

    private static Map<String, String> readLegacy(BufferedReader reader) throws IOException {
        var entries = new HashMap<String, String>();
        for (String line; (line = reader.readLine()) != null;) {
            int separator = line.indexOf('=');
            if (separator < 0 || line.startsWith("#")) continue;
            entries.put(line.substring(0, separator), LanguageFile.normalizeFormat(line.substring(separator + 1)));
        }
        return entries;
    }
}

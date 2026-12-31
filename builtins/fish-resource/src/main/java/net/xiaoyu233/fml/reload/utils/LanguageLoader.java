package net.xiaoyu233.fml.reload.utils;

import org.moddedmite.fishloader.builtin.resource.api.LanguageFile;
import net.minecraft.DefaultResourcePack;
import net.minecraft.Resource;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.ResourcePack;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.mite.api.LanguageReloadListener;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LanguageLoader {
    public interface PackSource {
        List<ResourcePack> fishloader$getPacks();
    }

    @FunctionalInterface
    public interface Listener extends LanguageReloadListener {
        void reload(Map<String, String> translations, String language);
    }

    private LanguageLoader() {}

    public static void load(ResourceManager manager, List<String> languages, Map<String, String> translations) {
        translations.clear();
        List<ResourcePack> packs = manager instanceof PackSource source ? source.fishloader$getPacks() : List.of();
        String enhanced = null;
        for (String language : languages) {
            // MITE.lang loads last and ships an English-only name for this additional mode.
            if ("MITE".equals(language) && languages.contains("zh_CN"))
                enhanced = translations.get("performance.enhanced");
            // Some installations omit the legacy language assets. Keep pack and mod overrides.
            if ("zh_CN".equals(language)) {
                var file = new ResourceLocation("fishloader", "video/zh_CN.lang", false);
                try (var input = LanguageLoader.class.getResourceAsStream("/net/xiaoyu233/fml/video/zh_CN.lang")) {
                    if (input != null) read(input, file, translations, false);
                } catch (IOException e) {
                    FishLoader.LOGGER.warn("Cannot load fallback video translations", e);
                }
            }
            FishLoader.invokeEntrypoints("languageReload", LanguageReloadListener.class, listener -> listener.reload(translations, language));
            if (packs.isEmpty()) {
                // Custom managers may only expose the combined resource view.
                loadCombined(manager, language, translations);
                continue;
            }
            // Language first, then pack priority, then file format within each pack.
            for (ResourcePack pack : packs) {
                for (String fileName : files(language)) {
                    for (Object domain : pack.getResourceDomains()) {
                        var file = new ResourceLocation((String) domain, "lang/" + fileName, false);
                        try {
                            if (pack.resourceExists(file)) read(pack.getInputStream(file), file, translations, pack instanceof DefaultResourcePack);
                        } catch (IOException | RuntimeException e) {
                            FishLoader.LOGGER.warn("Cannot load {} from {}: {}", file, pack.getPackName(), e.toString());
                        }
                    }
                }
            }
        }
        if (enhanced != null) translations.replace("performance.enhanced", "Enhanced", enhanced);
    }

    private static List<String> files(String language) {
        String modern = language.toLowerCase(java.util.Locale.ROOT);
        if (modern.equals(language)) return List.of(language + ".lang", language + ".json");
        return List.of(language + ".lang", language + ".json", modern + ".json");
    }

    private static void loadCombined(ResourceManager manager, String language, Map<String, String> translations) {
        for (String fileName : files(language)) {
            for (Object domain : manager.getResourceDomains()) {
                var file = new ResourceLocation((String) domain, "lang/" + fileName, false);
                try {
                    for (Object resource : resources(manager, file)) {
                        try {
                            read(((Resource) resource).getInputStream(), file, translations, false);
                        } catch (IOException | RuntimeException e) {
                            FishLoader.LOGGER.warn("Cannot read {}: {}", file, e.toString());
                        }
                    }
                } catch (FileNotFoundException missing) {
                    // Each format and locale is optional.
                } catch (IOException | RuntimeException e) {
                    FishLoader.LOGGER.warn("Cannot load {}: {}", file, e.toString());
                }
            }
        }
    }

    // MITE strips the checked exception from the interface but still throws it for missing files.
    private static List<?> resources(ResourceManager manager, ResourceLocation file) throws IOException {
        return manager.getAllResources(file);
    }

    private static void read(InputStream input, ResourceLocation file, Map<String, String> translations, boolean builtIn) throws IOException {
        Map<String, String> entries = new HashMap<>();
        try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            if (file.getResourcePath().endsWith(".json")) {
                LanguageFile.read(reader).forEach((key, value) -> {
                    if (!builtIn && (key.startsWith("menu.custom_options") || key.startsWith("menu.custom_screen_info")))
                        FishLoader.LOGGER.warn("Rejected protected language key {} from {}", key, file);
                    else entries.put(key, value);
                });
            } else {
                // Match MITE's first '=' split and numeric format conversion.
                for (String line; (line = reader.readLine()) != null;) {
                    int separator = line.indexOf('=');
                    if (separator < 0 || line.startsWith("#")) continue;
                    String value = LanguageFile.normalizeFormat(line.substring(separator + 1));
                    entries.put(line.substring(0, separator), value);
                }
            }
        }
        translations.putAll(entries);
    }
}

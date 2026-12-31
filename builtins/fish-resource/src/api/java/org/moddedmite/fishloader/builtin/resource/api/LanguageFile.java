package org.moddedmite.fishloader.builtin.resource.api;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.function.BiConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.StrictJsonParser;

/** Plain translations shared by the legacy client and dedicated server. */
public final class LanguageFile {
    private static final Pattern NUMBER_FORMAT = Pattern.compile("%(\\d+\\$)?[\\d.]*[df]");

    private LanguageFile() {}

    public static String normalizeFormat(String value) {
        return NUMBER_FORMAT.matcher(value).replaceAll("%$1s");
    }

    /** Both sides borrow the mounted client view. Decode a complete file before publishing any key. */
    public static void appendFrom(ResourceManager manager, String namespace, String languageCode,
                                  BiConsumer<Resource, Map<String, String>> append) {
        var id = Identifier.tryBuild(namespace, "lang/" + languageCode + ".json");
        if (id == null) return;
        for (var resource : manager.getResourceStack(id)) {
            Map<String, String> entries;
            try (var reader = resource.openAsReader()) {
                entries = read(reader);
            } catch (IOException | RuntimeException ex) {
                System.getLogger("fish-resource").log(System.Logger.Level.WARNING,
                        "Skipped " + id + " from " + resource.sourcePackId(), ex);
                continue;
            }
            append.accept(resource, entries);
        }
    }

    private static Map<String, String> read(Reader input) throws IOException {
        var entries = new HashMap<String, String>();
        for (var entry : StrictJsonParser.parse(input).getAsJsonObject().entrySet()) {
            if (!entry.getValue().isJsonPrimitive()) throw new IOException("Invalid translation " + entry.getKey());
            entries.put(entry.getKey(), normalizeFormat(entry.getValue().getAsString()));
        }
        return entries;
    }
}

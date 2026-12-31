package org.moddedmite.fishloader.builtin.resource.api;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.util.StrictJsonParser;

/** Plain translations shared by the legacy client and dedicated server. */
public final class LanguageFile {
    private static final Pattern NUMBER_FORMAT = Pattern.compile("%(\\d+\\$)?[\\d.]*[df]");

    private LanguageFile() {}

    public static String normalizeFormat(String value) {
        return NUMBER_FORMAT.matcher(value).replaceAll("%$1s");
    }

    public static Map<String, String> read(Reader input) throws IOException {
        var entries = new HashMap<String, String>();
        for (var entry : StrictJsonParser.parse(input).getAsJsonObject().entrySet()) {
            if (!entry.getValue().isJsonPrimitive()) throw new IOException("Invalid translation " + entry.getKey());
            entries.put(entry.getKey(), normalizeFormat(entry.getValue().getAsString()));
        }
        return entries;
    }
}

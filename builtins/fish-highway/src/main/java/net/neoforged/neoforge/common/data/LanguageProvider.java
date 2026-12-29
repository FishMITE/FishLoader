package net.neoforged.neoforge.common.data;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;

public abstract class LanguageProvider implements DataProvider {
    private final Identifier language;
    private final Path path;
    private final JsonObject translations = new JsonObject();

    protected LanguageProvider(PackOutput output, String locale) {
        this(output, output.getModIdOrThrow(), locale);
    }

    protected LanguageProvider(PackOutput output, String modId, String locale) {
        String name = locale.toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Invalid locale " + locale);
        language = Identifier.fromNamespaceAndPath(modId, name);
        path = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "lang").json(language);
    }

    protected abstract void addTranslations();

    private static String key(String prefix, Identifier id) {
        return prefix + "." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    public void addBlock(Identifier id, String name) { add(key("block", id), name); }
    public void addItem(Identifier id, String name) { add(key("item", id), name); }
    public void addEntityType(Identifier id, String name) { add(key("entity", id), name); }
    public void addBiome(Identifier id, String name) { add(key("biome", id), name); }
    public void addDimension(Identifier id, String name) { add(key("dimension", id), name); }
    public void addEnchantment(Identifier id, String name) { add(key("enchantment", id), name); }
    public void addEffect(Identifier id, String name) { add(key("effect", id), name); }
    public void addSubtitle(Identifier id, String name) { add(key("subtitles", id), name); }

    public void add(String key, String value) {
        if (key.isBlank() || translations.has(key)) {
            throw new IllegalArgumentException("Empty or duplicate translation " + key + " in " + language);
        }
        translations.addProperty(key, Objects.requireNonNull(value));
    }

    @Override public String getName() { return "Languages/" + language; }

    @Override public final CompletableFuture<?> run(CachedOutput output) {
        translations.keySet().clear();
        addTranslations();
        return DataProvider.saveStable(output, translations, path);
    }
}

package net.neoforged.neoforge.common.data;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.Potion;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.ModConfigSpec;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;

public abstract class LanguageProvider implements DataProvider {
    private final String locale;
    private final Identifier language;
    private final Path path;
    private final JsonObject translations = new JsonObject();

    protected LanguageProvider(PackOutput output, String locale) {
        this(output, output.getModIdOrThrow(), locale);
    }

    protected LanguageProvider(PackOutput output, String modId, String locale) {
        this.locale = locale;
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

    @Override public String getName() { return "Languages: " + locale + " for mod: " + language.getNamespace(); }

    @Override public final CompletableFuture<?> run(CachedOutput output) {
        translations.keySet().clear();
        addTranslations();
        return DataProvider.saveStable(output, translations, path);
    }

    public void addKey(ResourceKey<?> key, String type, String value) { add(key(type, key.identifier()), value); }
    public void addDimension(ResourceKey<?> key, String value) { addKey(key, "dimension", value); }
    public void addBiome(ResourceKey<?> key, String value) { addKey(key, "biome", value); }
    public void addFluid(Identifier id, String value) { add(key("fluid", id), value); }
    // Keep R196 classes out of overload resolution for the standalone datagen compiler.
    public void add(Object entry, String value) {
        Objects.requireNonNull(entry);
        add(GameKeys.description(entry), value);
    }
    private static final class GameKeys {
        static String description(Object entry) {
            return switch (entry) {
                case Block block -> block.getDescriptionId();
                case Item item -> item.getDescriptionId();
                case Potion effect -> effect.getName();
                case Fluid fluid -> key("fluid", BuiltInRegistries.FLUID.getKey(fluid));
                case EntityType<?> type -> type.getDescriptionId();
                default -> throw new IllegalArgumentException("Unsupported language entry " + entry.getClass());
            };
        }
    }
    public void add(TagKey<?> tag, String value) {
        add(key("tag." + tag.registry().identifier().toShortLanguageKey().replace('/', '.'), tag.location()), value);
    }
    public void addBlock(Supplier<? extends Block> block, String value) { add(block.get(), value); }
    public void addItem(Supplier<? extends Item> item, String value) { add(item.get(), value); }
    public void addEffect(Supplier<? extends Potion> effect, String value) { add(effect.get(), value); }
    public void addFluid(Supplier<? extends Fluid> fluid, String value) { add(fluid.get(), value); }
    public void addEntityType(Supplier<? extends EntityType<?>> type, String value) { add(type.get(), value); }
    public void addTag(Supplier<? extends TagKey<?>> tag, String value) { add(tag.get(), value); }

    public void addConfigCategory(String key, String name, String button, String tooltip) {
        add(key, name);
        add(key + ".button", button);
        add(key + ".tooltip", tooltip);
    }
    public void addConfigValue(ModConfigSpec.ConfigValue<?> config, String value) {
        String key = config.getTranslationKey();
        if (key == null) return;
        add(key, value);
        if (config.getComment() != null) add(key + ".tooltip", config.getComment());
    }
}

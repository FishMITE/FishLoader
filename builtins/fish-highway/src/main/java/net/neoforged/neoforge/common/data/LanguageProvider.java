/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.FileUtil;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.Tags;

public abstract class LanguageProvider implements DataProvider {
    private static final Codec<Map<String, String>> CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING);

    private final Map<String, String> data = new TreeMap<>();
    private final PackOutput output;
    private final String modid;
    private final String locale;

    public LanguageProvider(PackOutput output, String locale) {
        this.output = output;
        this.modid = output.getModIdOrThrow();
        // Keep the original locale spelling, but never accept a path as a file name.
        if (!locale.matches("[a-zA-Z0-9_-]+")) throw new IllegalArgumentException("Invalid locale " + locale);
        FileUtil.validatePath(this.modid);
        this.locale = locale;
    }

    protected abstract void addTranslations();

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        addTranslations();

        if (!data.isEmpty())
            return save(cache, this.output.getOutputFolder(PackOutput.Target.RESOURCE_PACK).resolve(this.modid).resolve("lang").resolve(this.locale + ".json"));

        return CompletableFuture.allOf();
    }

    @Override
    public String getName() {
        return "Languages: " + locale + " for mod: " + modid;
    }

    private CompletableFuture<?> save(CachedOutput cache, Path target) {
        final JsonElement json = CODEC.encode(this.data, JsonOps.INSTANCE, new JsonObject()).getOrThrow();
        return DataProvider.saveStable(cache, json, target);
    }

    public void addBlock(Supplier<? extends Block> key, String name) {
        add(key.get(), name);
    }

    public void add(Block key, String name) {
        add(key.getDescriptionId(), name);
    }

    public void addItem(Supplier<? extends Item> key, String name) {
        add(key.get(), name);
    }

    public void add(Item key, String name) {
        add(key.getDescriptionId(), name);
    }

    public void addEntityType(Supplier<? extends EntityType<?>> key, String name) {
        add(key.get(), name);
    }

    public void add(EntityType<?> key, String name) {
        add(key.getDescriptionId(), name);
    }

    public void addEffect(Supplier<? extends net.minecraft.world.effect.MobEffect> key, String name) {
        add(key.get(), name);
    }

    public void add(net.minecraft.world.effect.MobEffect effect, String name) {
        add(effect.getDescriptionId(), name);
    }

    public void addTag(Supplier<? extends TagKey<?>> key, String name) {
        add(key.get(), name);
    }

    public void add(TagKey<?> tagKey, String name) {
        add(Tags.getTagTranslationKey(tagKey), name);
    }

    public void add(String key, String value) {
        if (data.put(key, java.util.Objects.requireNonNull(value)) != null) {
            throw new IllegalStateException("Duplicate translation key " + key);
        }
    }

    public void addBiome(ResourceKey<Biome> biome, String value) {
        addKey(biome, "biome", value);
    }

    public void addKey(ResourceKey<?> registryKey, String type, String value) {
        add(registryKey.identifier().toLanguageKey(type), value);
    }

    public void addConfigCategory(String key, String catValue, String catButtonValue, String catTooltipValue) {
        add(key, catValue);
        add(key + ".button", catButtonValue);
        add(key + ".tooltip", catTooltipValue);
    }

    public void addConfigValue(ModConfigSpec.ConfigValue<?> configValue, String value) {
        var translationKey = configValue.getSpec().getTranslationKey();

        if (translationKey == null) {
            return;
        }

        add(translationKey, value);

        var comment = configValue.getSpec().getComment();

        if (comment != null) {
            add(translationKey + ".tooltip", comment);
        }
    }
}

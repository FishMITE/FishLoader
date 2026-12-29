package net.neoforged.neoforge.common.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.NeoForgeLootModifiers;

/** Strict NeoForge 26.4 GlobalLootModifierProvider: writes per-modifier JSONs and data/neoforge/loot_modifiers/global_loot_modifiers.json. */
public abstract class GlobalLootModifierProvider implements DataProvider {
    private record Entry(IGlobalLootModifier modifier, List<ICondition> conditions) {}

    private final PackOutput output;
    private final CompletableFuture<HolderLookup.Provider> registriesFuture;
    protected HolderLookup.Provider registries;
    private final String modid;
    private final Map<String, Entry> toSerialize = new LinkedHashMap<>();
    private boolean replace;

    protected GlobalLootModifierProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries, String modid) {
        this.output = Objects.requireNonNull(output);
        this.registriesFuture = Objects.requireNonNull(registries);
        this.modid = Objects.requireNonNull(modid);
    }

    protected abstract void start();

    protected void replace(boolean replace) { this.replace = replace; }

    protected <T extends IGlobalLootModifier> void add(String modifier, T instance, List<ICondition> conditions) {
        if (toSerialize.putIfAbsent(Objects.requireNonNull(modifier), new Entry(Objects.requireNonNull(instance), List.copyOf(conditions))) != null) {
            throw new IllegalArgumentException("Duplicate loot modifier " + modid + ":" + modifier);
        }
    }

    protected <T extends IGlobalLootModifier> void add(String modifier, T instance, ICondition... conditions) {
        add(modifier, instance, List.of(conditions));
    }

    @Override public String getName() { return "Global Loot Modifiers : " + modid; }

    @Override
    public final CompletableFuture<?> run(CachedOutput sink) {
        return registriesFuture.thenCompose(provider -> {
            LootRegistries.bootstrap();
            NeoForgeLootModifiers.bootstrap();
            this.registries = provider;
            this.toSerialize.clear();
            this.replace = false;
            start();

            var ops = RegistryOps.forLookup(provider);
            var tasks = new ArrayList<CompletableFuture<?>>();
            var modPaths = output.createPathProvider(PackOutput.Target.DATA_PACK, "loot_modifiers");
            var entries = new JsonArray();

            toSerialize.forEach((name, entry) -> {
                var id = Identifier.fromNamespaceAndPath(modid, name);
                entries.add(id.toString());
                var json = IGlobalLootModifier.DIRECT_CODEC.encodeStart(ops, entry.modifier).getOrThrow();
                var cache = sink.withConditions(entry.conditions);
                tasks.add(DataProvider.saveStable(cache, json, modPaths.json(id), entry.conditions));
            });

            var manifest = new JsonObject();
            manifest.addProperty("replace", replace);
            manifest.add("entries", entries);
            var manifestPath = output.getOutputFolder(PackOutput.Target.DATA_PACK)
                    .resolve("neoforge/loot_modifiers/global_loot_modifiers.json");
            tasks.add(DataProvider.saveStable(sink, manifest, manifestPath));

            return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
        });
    }
}

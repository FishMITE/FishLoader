package org.moddedmite.fishloader.builtin.highway.game.advancements;

import com.google.gson.JsonElement;
import java.io.IOException;
import java.util.*;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

public record AdvancementData(ServerAdvancementManager manager, HolderLookup.Provider registries,
        Map<Identifier, Advancement> entries, List<Identifier> ids) {
    private static final AdvancementData EMPTY = build(HolderLookup.Provider.EMPTY, new TreeMap<>());

    public static AdvancementData current() {
        var game = HighwayResourceReload.game();
        return game == null ? EMPTY : game.advancements();
    }

    private static AdvancementData build(HolderLookup.Provider lookup, SortedMap<Identifier, Advancement> entries) {
        var registry = new MappedRegistry<Advancement>(Registries.ADVANCEMENT);
        entries.forEach((id, value) -> Registry.register(registry, id, value));
        var provider = HolderLookup.Provider.create(registry.freeze()).withFallback(lookup);
        return new AdvancementData(new ServerAdvancementManager(provider), provider,
                Collections.unmodifiableSortedMap(entries), List.copyOf(entries.keySet()));
    }

    public static AdvancementData prepare(HighwayResourceManager resources, ConditionDiagnostics report,
            CraftingPacks.State recipes, HolderLookup.Provider lookup, ConditionalOps<JsonElement> context) throws IOException {
        var recipeRegistry = new MappedRegistry<Recipe<?>>(Registries.RECIPE);
        for (var recipe : recipes.manager().getRecipes()) Registry.register(recipeRegistry, recipe.id(), recipe.value());
        var provider = HolderLookup.Provider.create(recipeRegistry.freeze()).withFallback(lookup);
        var ops = provider.jsonOps();
        var entries = new TreeMap<Identifier, Advancement>();
        for (var file : resources.data().winners("advancement")) {
            try {
                var json = file.filter(file.readJson(), context, report);
                if (json.isEmpty()) continue;
                var value = Advancement.CODEC.parse(ops, json.get()).getOrThrow();
                if (!value.rewards().recipes().isEmpty() || value.rewards().function().isPresent())
                    throw new IllegalArgumentException("R196 cannot execute rewards.recipes or rewards.function");
                entries.put(file.id(), value);
            } catch (RuntimeException e) {
                throw new IOException("Invalid advancement " + file.id() + " in " + file.origin() + ": " + e.getMessage(), e);
            }
        }
        return build(provider, entries);
    }
}

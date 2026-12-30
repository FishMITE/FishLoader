package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierPacks;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierReport;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;

import java.io.IOException;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;

/** Cross-references are checked against this attempt, before native writes or publication. */
public record GameData(LootPacks.State loot, BiomeRules biomes, BiomeRules generation, StructureRules structures,
                ModifierReport report, CraftingPacks.State recipes, AdvancementPacks.State advancements) {
    static GameData prepare(HighwayResourceManager resources, ConditionDiagnostics report, BiomeRules generation,
                            net.minecraft.core.HolderLookup.Provider lookup, net.minecraft.server.ReloadableServerResources session) throws IOException {
        if (session == null) lookup = DatapackRegistries.INSTANCE.startupWorldgen(resources, lookup);
        var context = session == null
                ? org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles.conditions(lookup, true)
                : new net.neoforged.neoforge.common.conditions.ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE,
                        (net.minecraft.core.HolderLookup.Provider) session.getConditionContext().registries(), session.getConditionContext());
        var modifiers = ModifierPacks.prepare(resources, report, context);
        var biomes = new BiomeRules(modifiers, resources, lookup.registryOrThrow(net.minecraft.core.registries.Registries.BIOME));
        var structures = new StructureRules(modifiers, lookup.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE));
        var loot = LootPacks.prepare(resources, modifiers, report, lookup, context);
        if (session != null) {
            session.installLootTables(loot.registry());
            session.installReloadableRegistries(loot.holder());
        }
        var recipes = CraftingPacks.prepare(resources, report, lookup, session);
        var advancements = AdvancementPacks.prepare(resources, report, recipes, context);
        var fixed = generation == null ? biomes : generation;
        return new GameData(loot, biomes, fixed, structures, new ModifierReport(modifiers, biomes.pendingGeneration(fixed)), recipes, advancements);
    }
}

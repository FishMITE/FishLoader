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
        var modifiers = ModifierPacks.prepare(resources, report, lookup);
        var biomes = new BiomeRules(modifiers, resources);
        var structures = new StructureRules(modifiers, resources);
        var loot = LootPacks.prepare(resources, modifiers, report, lookup);
        if (session != null) {
            session.installLootTables(loot.registry());
            session.installReloadableRegistries(loot.holder());
        }
        var recipes = CraftingPacks.prepare(resources, report, lookup, session);
        var advancements = AdvancementPacks.prepare(resources, report, recipes);
        var fixed = generation == null ? biomes : generation;
        return new GameData(loot, biomes, fixed, structures, new ModifierReport(modifiers, biomes.pendingGeneration(fixed)), recipes, advancements);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierReport;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;

import java.io.IOException;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;

/** Cross-references are checked against this attempt, before native writes or publication. */
public record GameData(LootPacks.State loot, BiomeRules biomes, BiomeRules generation, StructureRules structures,
                ModifierReport report, CraftingPacks.State recipes, AdvancementData advancements) {
    static GameData prepare(HighwayResourceManager resources, ConditionDiagnostics report, BiomeRules generation,
                            net.minecraft.core.HolderLookup.Provider lookup, net.minecraft.server.ReloadableServerResources session) throws IOException {
        if (session == null) lookup = DatapackRegistries.INSTANCE.startupRegistries(resources, lookup);
        var context = session == null
                ? org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles.conditions(lookup, true)
                : new net.neoforged.neoforge.common.conditions.ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE,
                        (net.minecraft.core.HolderLookup.Provider) session.getConditionContext().registries(), session.getConditionContext());
        var prepared = LootPacks.prepare(resources, report, lookup, context);
        var modifiers = prepared.modifiers();
        var biomes = new BiomeRules(resources, HighwayResourceReload.access(lookup));
        var structures = new StructureRules(HighwayResourceReload.access(lookup));
        var loot = prepared.loot();
        if (session != null) {
            session.installLootTables(loot.registry());
            session.installReloadableRegistries(loot.holder());
        }
        var recipes = CraftingPacks.prepare(resources, report, lookup, session);
        var advancements = AdvancementData.prepare(resources, report, recipes, loot.holder().lookup().withFallback(lookup), context);
        if (session != null) session.installReloadableRegistries(new net.minecraft.server.ReloadableRegistries.Holder(advancements.registries()));
        var fixed = generation == null ? biomes : generation;
        return new GameData(loot, biomes, fixed, structures, ModifierReport.create(modifiers, biomes.pendingGeneration(fixed), resources,
                lookup), recipes, advancements);
    }
}

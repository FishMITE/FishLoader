package smoke;

import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.modifier.MobSpawnSettingsModifier;
import net.neoforged.neoforge.common.world.EnvironmentAttributeMapBuilder;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.util.valueproviders.FloatProviders;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.UniformFloat;
import net.minecraft.util.valueproviders.ClampedNormalFloat;
import net.minecraft.util.valueproviders.TrapezoidFloat;
import net.minecraft.util.valueproviders.UniformInt;
import net.neoforged.neoforge.common.world.MobSpawnSettingsBuilder;
import com.mojang.serialization.JsonOps;
import net.minecraft.server.ReloadableServerResources;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ModifierDiagnostics;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

final class ReloadChecks {
    static boolean failConstructor;

    private static MobSpawnSettings plainSpawns(Identifier id) {
        return HighwayResourceReload.game().biomes().attributes(id, BiomeGenBase.hell)
                .applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY);
    }

    private static void verifyFloatProviders() {
        var codec = FloatProviders.codec(-1, 1);
        for (var provider : List.of(ConstantFloat.of(0.5F), UniformFloat.of(0, 1),
                ClampedNormalFloat.of(0, 0.5F, -1, 1), TrapezoidFloat.of(-1, 1, 0.2F))) {
            var json = codec.encodeStart(JsonOps.INSTANCE, provider).getOrThrow();
            if (!provider.equals(codec.parse(JsonOps.INSTANCE, json).getOrThrow()))
                throw new AssertionError("Float provider round trip " + json);
        }
        if (codec.encodeStart(JsonOps.INSTANCE, UniformFloat.of(0, 2)).result().isPresent())
            throw new AssertionError("Accepted float provider above maximum");
    }

    private static void verifySpawnSettings() {
        var pig = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValueOrThrow(Identifier.parse("pig"));
        var original = new MobSpawnSettings.Builder().addSpawn(pig, 4, 1, 2)
                .addMobSpawnCost(pig, 1.0, 0.75).noSpawns(MobCategory.MONSTER).build();
        var json = MobSpawnSettings.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
        var settings = MobSpawnSettings.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var spawn = settings.getMobsToSpawn(MobCategory.CREATURE).unwrap().getFirst();
        if (spawn.value().type() != pig || spawn.weight() != 4 || !UniformInt.of(1, 2).equals(spawn.value().count())
                || settings.getMobSpawnCost(pig).charge() != 1.0 || settings.getMobSpawnCost(pig).energyBudget() != 0.75
                || !settings.getMobsInCategory(MobCategory.MONSTER).isEmpty()
                || settings.getMobsInCategory(MobCategory.AMBIENT) != null)
            throw new AssertionError("Spawn settings round trip " + json);
        var changed = new MobSpawnSettingsBuilder(settings).removeSpawnCost(pig)
                .removeSpawns(entry -> entry.value().type() == pig).build();
        if (changed.getMobSpawnCost(pig) != null || !changed.getMobsToSpawn(MobCategory.CREATURE).isEmpty()
                || settings.getMobsToSpawn(MobCategory.CREATURE).isEmpty() || settings.getMobSpawnCost(pig) == null)
            throw new AssertionError("Shared mutable spawn settings");
        var key = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var base = EnvironmentAttributeMap.builder().set(key, settings).build();
        var overlay = EnvironmentAttributeMap.builder().modify(key, MobSpawnSettingsModifier.overlay(),
                new MobSpawnSettings.Builder().noSpawns(MobCategory.CREATURE).build()).build();
        var encoded = EnvironmentAttributeMap.CODEC.encodeStart(JsonOps.INSTANCE, overlay).getOrThrow();
        var decoded = EnvironmentAttributeMap.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        if (EnvironmentAttributeMapBuilder.copyOf(decoded).get(key).modifier() != MobSpawnSettingsModifier.overlay()
                || EnvironmentAttributeMap.NETWORK_CODEC.encodeStart(JsonOps.INSTANCE, decoded).getOrThrow().getAsJsonObject().size() != 0)
            throw new AssertionError("Incorrect spawn modifier or network visibility " + encoded);
        var merged = EnvironmentAttributeSystem.builder().addConstantLayer(base).addConstantLayer(decoded).build().getDimensionValue(key);
        if (!merged.getMobsToSpawn(MobCategory.CREATURE).isEmpty() || merged.getMobsInCategory(MobCategory.MONSTER) == null
                || merged.getMobsInCategory(MobCategory.AMBIENT) != null || merged.getMobSpawnCost(pig) == null)
            throw new AssertionError("Spawn overlay lost inherited entries or ignored explicit empty category");
        var invalid = com.google.gson.JsonParser.parseString("""
                {"type":"minecraft:uniform","min_inclusive":4,"max_inclusive":2}
                """);
        if (IntProviders.CODEC.parse(JsonOps.INSTANCE, invalid).result().isPresent())
            throw new AssertionError("Accepted inverted spawn counts");
    }

    private static final String OFF = """
            {"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"missing"}]}
            """;
    private static final String ZINC = """
            {"values":["example:zinc"]}
            """;

    static void reload(Object owner) throws Exception {
        var method = HighwayResourceReload.class.getDeclaredMethod("reloadAll", Object.class);
        method.setAccessible(true);
        try { method.invoke(null, owner); }
        catch (InvocationTargetException ex) {
            if (ex.getCause() instanceof Exception cause) throw cause;
            throw ex;
        }
    }

    private static void reject(Object owner, String reason) throws Exception {
        var previous = ReloadableServerResources.current();
        try {
            reload(owner);
            throw new AssertionError("Accepted " + reason);
        } catch (Exception ex) {
            Throwable cause = ex;
            while (cause != null && !String.valueOf(cause.getMessage()).contains(reason)) cause = cause.getCause();
            if (cause == null) throw ex;
        }
        if (previous != ReloadableServerResources.current()) throw new AssertionError("Published failed reload");
    }

    private record ItemState(List<IRecipe> slots, int count, List<?> products, boolean product, float difficulty) {
        static ItemState read(Item item) {
            var access = (NativeRecipes.Access)item;
            return new ItemState(Arrays.asList(item.recipes.clone()), item.num_recipes,
                    List.copyOf(access.highway$products()), access.highway$product(), access.highway$difficulty());
        }
    }

    private static Path file(Path data, String name) throws Exception {
        var path = data.resolve(name + ".json");
        Files.createDirectories(path.getParent());
        return path;
    }

    @SuppressWarnings("unchecked")
    static void verify(Object owner, Path save, Path data, Path ingredient) throws Exception {
        verifyFloatProviders();
        verifySpawnSettings();
        var zinc = ITEM.getValueOrThrow(Identifier.parse("example:zinc"));
        var probe = ITEM.getValueOrThrow(Identifier.parse("probe:custom_item"));
        var output = Item.copperNugget;
        // Simulate another mod appending a recipe after Fish bootstrapped, on the same output.
        var foreign = new ShapelessRecipes(new ItemStack(output), new ArrayList<>(List.of(new ItemStack(Item.stick))), false);
        CraftingManager.getInstance().getRecipeList().add(foreign);
        var before = ItemState.read(output);
        var original = ItemState.read(zinc);
        List<IRecipe> manager = CraftingManager.getInstance().getRecipeList();
        var recipes = List.copyOf(manager);
        var startupDefinitions = CraftingPacks.manifest();
        Map<Integer,ItemStack> furnace = FurnaceRecipes.smelting().getSmeltingList();
        var slots = Map.copyOf(furnace);
        var plainFile = file(data, "example/worldgen/biome/plain");
        Files.writeString(plainFile, """
                {"features":[],"carvers":[],"has_precipitation":true,"temperature":0.8,"downfall":0.4,"effects":{"water_color":"#3f76e4"}}
                """);
        Files.writeString(file(data, "example/worldgen/placed_feature/ore"), """
                {"feature":{"type":"minecraft:no_op"},"placement":[]}
                """);
        Files.writeString(file(data, "example/tags/worldgen/placed_feature/ores"), """
                {"values":["example:ore"]}
                """);
        var cooling = file(data, "example/neoforge/biome_modifier/cooling");
        Files.writeString(cooling, """
                {"type":"example:cool_biome","biomes":"example:plain"}
                """);
        var modifier = file(data, "example/neoforge/biome_modifier/plain_ore");
        Files.writeString(modifier, """
                {"type":"neoforge:add_features","biomes":"example:plain","features":"#example:ores","step":"raw_generation"}
                """);
        HighwayResourceReload.open(owner, save);
        var resistance = new net.minecraft.world.item.component.DamageResistant(
                HighwayResourceReload.currentRegistries().getOrThrow(net.minecraft.tags.DamageTypeTags.IS_FIRE));
        if (!resistance.isResistantTo(net.minecraft.DamageSource.inFire) || resistance.isResistantTo(net.minecraft.DamageSource.drown))
            throw new AssertionError("Damage type tag did not select fire");
        var resistantStack = new ItemStack(Item.stick);
        ((net.minecraft.core.component.MutableDataComponentHolder)(Object) resistantStack)
                .set(net.minecraft.core.component.DataComponents.DAMAGE_RESISTANT, resistance);
        var copy = ItemStack.loadItemStackFromNBT(resistantStack.writeToNBT(new net.minecraft.NBTTagCompound()));
        if (((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object) copy).canBeHurtBy(net.minecraft.DamageSource.inFire))
            throw new AssertionError("Damage type tag lost on stack save");
        for (int i = 0; i <= 100; i++) {
            boolean added = (i % 2) == 0;
            if (i > 0) {
                Files.writeString(ingredient, added ? ZINC : "{\"values\":[]}");
                reload(owner);
            }
            if (!manager.contains(foreign) || manager.size() != recipes.size() || output.num_recipes != before.count
                    || furnace.containsKey(zinc.itemID) != added
                    || (added && furnace.get(zinc.itemID).getItem() != output))
                throw new AssertionError("Native recipe leak at " + i);
            if (!added && !original.equals(ItemState.read(zinc))) throw new AssertionError("Stale reverse index");
            var grid = new InventoryCrafting(null, 3, 3);
            grid.setInventory(new ItemStack[]{new ItemStack(zinc), new ItemStack(Item.stick), null, null, null, null, null, null, null});
            if (manager.stream().anyMatch(r -> CraftingPacks.recipeId(r) != null && r.matches(grid, null)) != added)
                throw new AssertionError("Stale crafting predicate");
        }
        var current = List.copyOf(manager);
        var currentSlots = Map.copyOf(furnace);
        var currentItems = List.of(ItemState.read(output), ItemState.read(zinc), ItemState.read(probe));
        var broken = file(data, "example/recipe/zz_broken");
        Files.writeString(broken, """
                {"type":"minecraft:crafting_shapeless","ingredients":["probe:custom_item"],
                 "result":{"id":"mite:copper_nugget"}}
                """);
        failConstructor = true;
        try { reject(owner, "probe constructor failure"); }
        finally { failConstructor = false; }
        if (!current.equals(manager) || !currentSlots.equals(furnace)
                || !currentItems.equals(List.of(ItemState.read(output), ItemState.read(zinc), ItemState.read(probe))))
            throw new AssertionError("Partial constructor writes survived rollback");
        Files.writeString(broken, """
                {"type":"minecraft:smelting","ingredient":"minecraft:sand","result":{"id":"mite:copper_nugget"}}
                """);
        reload(owner);
        if (FurnaceRecipes.smelting().getSmeltingResult(new ItemStack(Block.sand, 4), 2).itemID != Block.glass.blockID)
            throw new AssertionError("Native priority tie");
        Files.writeString(broken, """
                {"type":"minecraft:crafting_shaped","key":{"C":"#example:copper"},"pattern":["CCC","CCC","CCC"],
                 "result":{"id":"mite:copper_nugget"}}
                """);
        reload(owner);
        if (manager.size() != current.size() + 1) throw new AssertionError("Expanded alternatives");
        Files.delete(broken);
        var reaction = file(data, "example/advancement/reaction");
        Files.writeString(reaction, """
                {"criteria":{"tool":{"trigger":"example:signal","conditions":{"name":"mite:nether/crystal_breaker"}}}}
                """);
        var reward = file(data, "example/advancement/reward");
        var loot = file(data, "example/loot_table/reward");
        var tool = file(data, "mite/advancement/story/build_better_pickaxe");
        Files.writeString(reward, """
                {"criteria":{"signal":{"trigger":"example:signal","conditions":{"name":"ready"}}},
                 "rewards":{"experience":5,"loot":["example:reward"]}}
                """);
        Files.writeString(loot, """
                {"type":"minecraft:advancement_reward","pools":[{"rolls":1,
                 "entries":[{"type":"minecraft:item","name":"mite:copper_ingot",
                    "functions":[{"function":"minecraft:set_count","count":3}]}]}]}
                """);
        Files.writeString(tool, """
                {"criteria":{"complete":{"trigger":"minecraft:impossible"}}}
                """);
        reload(owner);
        AdvancementChecks.rewards();
        Files.delete(tool);
        Files.delete(loot);
        Files.delete(reward);
        Files.delete(reaction);
        reload(owner);
        current = List.copyOf(manager);
        currentSlots = Map.copyOf(furnace);
        Files.delete(ingredient);
        var shaped = file(data, "example/recipe/shaped");
        Files.writeString(shaped, OFF);
        reject(owner, "example:shaped");
        if (!current.equals(manager) || !currentSlots.equals(furnace) || !HighwayResourceReload.requiresTagSync())
            throw new AssertionError("Failed advancement validation changed recipes or tags");

        var playerOne = AdvancementChecks.player();
        var progress = AdvancementChecks.progress(playerOne);
        var other = AdvancementChecks.progress(AdvancementChecks.player());
        var client = new AdvancementSync();
        var second = new AdvancementSync();
        var messages = new ArrayList<String>();
        var copper = Identifier.parse("example:copper");
        playerOne.inventory.setInventorySlotContents(0, new ItemStack(Item.ingotCopper));
        var craft = Identifier.parse("example:craft");
        var first = Identifier.parse("example:shaped");
        var oldRecipe = manager.stream().filter(r -> first.equals(CraftingPacks.recipeId(r))).findFirst().orElseThrow();
        AdvancementChecks.craft(playerOne, first);
        progress.flush(client::receive);
        other.flush(second::receive);
        if (!client.completed(copper) || second.completed(copper)) throw new AssertionError("Mixed player progress");
        var hidden = new ArrayList<Path>();
        for (var id : AdvancementData.current().ids())
            hidden.add(Files.writeString(file(data, id.getNamespace() + "/advancement/" + id.getPath()), OFF));
        var zombie = file(data, "example/loot_table/entities/zombie");
        Files.writeString(zombie, OFF);
        var structure = file(data, "example/neoforge/structure_modifier/post");
        var structureTag = file(data, "example/tags/worldgen/structure/houses");
        Files.writeString(structureTag, "{\"values\":[\"example:post\"]}");
        Files.writeString(structure, """
                {"type":"neoforge:add_spawns","structures":"#example:houses",
                 "spawners":{"type":"minecraft:pig","weight":4,"count":{"type":"minecraft:uniform","min_inclusive":1,"max_inclusive":2}}}
                """);
        reject(owner, "minecraft:worldgen/structure]: [example:post]");
        var post = file(data, "example/worldgen/structure/post");
        Files.writeString(post, """
                {"processors":"example:paint","size":1,"start_pool":"example:start","step":0}
                """);
        var whole = file(data, "example/neoforge/structure_modifier/a_whole");
        Files.writeString(whole, """
                {"type":"example:whole_structure","structures":"example:post"}
                """);
        var box = new StructureIndex.Box(0,0,0,4,4,4);
        var index = new StructureIndex(List.of(new StructureIndex.Reference(Identifier.parse("example:post"), box, List.of(new StructureIndex.Box(0,0,0,1,1,1)))));
        var plain = Identifier.parse("example:plain");
        var plan = BiomeEdits.plan(plain);
        BiomeRules.legacyBiomes().forEach((id, biome) ->
                BiomeRules.validateSpawns(HighwayResourceReload.game().biomes().attributes(id, biome).applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY)));
        var clock = file(data, "example/world_clock/spawns");
        var timeline = file(data, "example/timeline/spawns");
        Files.writeString(clock, "{}");
        Files.writeString(timeline, """
                {"clock":"example:spawns","tracks":{"minecraft:gameplay/natural_mob_spawns":{
                  "modifier":"overlay","keyframes":[{"ticks":0,"value":{"spawn_costs":{},"spawns_by_category":{
                    "creature":[{"type":"minecraft:pig","weight":4,
                      "count":{"type":"minecraft:biased_to_bottom","min_inclusive":1,"max_inclusive":2}}]}}}]}}}
                """);
        reject(owner, "Unsupported R196 spawn count distribution");
        Files.delete(timeline);
        Files.delete(clock);
        Files.writeString(plainFile, """
                {"features":[],"carvers":[],"has_precipitation":true,"temperature":0.8,"downfall":0.4,"effects":{"water_color":"#3f76e4"},
                 "attributes":{"minecraft:gameplay/fast_lava":true}}
                """);
        reject(owner, "cannot be positional");
        Files.writeString(plainFile, """
                {"features":[],"carvers":[],"has_precipitation":true,"temperature":0.8,"downfall":0.4,"effects":{"water_color":"#3f76e4"},
                 "attributes":{"minecraft:visual/fog_color":"#92a6ac","minecraft:gameplay/natural_mob_spawns":{
                  "modifier":"overlay","argument":{"spawn_costs":{},"spawns_by_category":{"monster":[]}}}}}
                """);
        Files.writeString(modifier, """
                {"type":"neoforge:add_spawns","biomes":"example:plain",
                 "spawners":{"type":"minecraft:pig","weight":4,"count":{"type":"minecraft:uniform","min_inclusive":1,"max_inclusive":2}}}
                """);
        reload(owner);
        progress.flush(client::receive);
        other.flush(second::receive);
        if (!AdvancementData.current().ids().isEmpty() || client.count(copper) != 0 || client.pollToast() != null
                || second.visibilityRevision() == 0 || !HighwayResourceReload.requiresDefinitionSync()
                || CraftingPacks.result(Identifier.parse("example:shaped")) != null)
            throw new AssertionError("Deleted recipes or advancement progress still visible");
        if (rollZombie() || plan.features().isEmpty() || !plan.equals(BiomeEdits.plan(plain))
                || plainSpawns(plain).getMobsToSpawn(MobCategory.CREATURE).unwrap().size() != 1)
            throw new AssertionError("Wrong live spawn, generation or loot version");
        var declared = HighwayResourceReload.currentRegistries().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getValueOrThrow(plain);
        if (declared.getBaseTemperature() != 0.55F
                || declared.modifiableBiomeInfo().getOriginalBiomeInfo().climateSettings().temperature() != 0.8F)
            throw new AssertionError("Third-party biome modifier missing or applied repeatedly");
        var synced = net.minecraft.world.level.biome.Biome.NETWORK_CODEC.encodeStart(JsonOps.INSTANCE, declared)
                .getOrThrow().getAsJsonObject().getAsJsonObject("attributes");
        if (synced.size() != 1 || !synced.has("minecraft:visual/fog_color")
                || !plainSpawns(plain).getMobsToSpawn(MobCategory.MONSTER).isEmpty()
                || declared.getAttributes().applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY)
                        .getMobsToSpawn(MobCategory.CREATURE).unwrap().size() != 1
                || !declared.modifiableBiomeInfo().getOriginalBiomeInfo().attributes()
                        .applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY)
                        .getMobsToSpawn(MobCategory.CREATURE).isEmpty())
            throw new AssertionError("Biome attribute projection leaked server data or changed original " + synced);
        Files.writeString(plainFile, """
                {"features":[],"carvers":[],"has_precipitation":true,"temperature":0.8,"downfall":0.4,"effects":{"water_color":"#3f76e4"},
                 "attributes":{"minecraft:gameplay/natural_mob_spawns":{"spawn_costs":{},"spawns_by_category":{}}}}
                """);
        var diagnostics = ModifierDiagnostics.of(Packet.class).execute("inspect", "example:plain_ore");
        if (diagnostics.stream().noneMatch(line -> line.contains("requires_world_restart") && line.contains("example:ore"))
                || StructureRules.spawns(index, 2, 2, 2, "animal", List.of()).size() != 1)
            throw new AssertionError("Structure or restart diagnostics " + diagnostics);
        Files.writeString(structure, Files.readString(structure).replace("minecraft:uniform", "minecraft:biased_to_bottom"));
        reject(owner, "Unsupported R196 spawn count distribution");
        if (StructureRules.spawns(index, 2, 2, 2, "animal", List.of()).size() != 1)
            throw new AssertionError("Failed reload discarded the live structure override");
        Files.delete(whole);
        var removal = file(data, "example/neoforge/structure_modifier/remove");
        Files.writeString(removal, """
                {"type":"neoforge:remove_spawns","structures":"example:post","entity_types":"minecraft:pig"}
                """);
        Files.writeString(structure, Files.readString(structure).replace("minecraft:biased_to_bottom", "minecraft:uniform"));
        reload(owner);
        if (!plainSpawns(plain).getMobsToSpawn(MobCategory.CREATURE).isEmpty())
            throw new AssertionError("Biome modifier replaced explicit spawn override");
        Files.delete(cooling);
        Files.delete(plainFile);
        reject(owner, "example:plain");
        Files.delete(modifier);
        var fallback = List.of("fallback");
        if (!StructureRules.spawns(index, 0, 0, 0, "animal", fallback).isEmpty()
                || StructureRules.spawns(index, 2, 2, 2, "animal", fallback) != fallback)
            throw new AssertionError("Empty piece override or removed whole-structure rule lost");
        Files.writeString(removal, """
                {"type":"neoforge:clear_spawns","structures":"#example:houses"}
                """);
        reload(owner);
        if (StructureRules.spawns(index, 0, 0, 0, "animal", fallback) != fallback)
            throw new AssertionError("Clear did not restore biome spawns");
        Files.writeString(removal, """
                {"type":"neoforge:remove_spawns","structures":"minecraft:swamp_hut","entity_types":"minecraft:witch"}
                """);
        Files.writeString(structureTag, "{\"values\":[]}");
        reload(owner);
        if (StructureRules.spawns(index, 0, 0, 0, "animal", fallback) != fallback)
            throw new AssertionError("Retained stale structure tag");
        var monsters = List.of(new SpawnListEntry(EntityWitch.class, 2, 1, 1), new SpawnListEntry(EntityZombie.class, 5, 2, 4));
        var hut = StructureRules.hut(monsters, List::of);
        if (hut.size() != 1 || !(hut.getFirst() instanceof SpawnListEntry entry)
                || entry.entityClass != EntityZombie.class || entry.minGroupCount != 2 || entry.maxGroupCount != 4)
            throw new AssertionError("Lost native hut spawns " + hut);
        Files.delete(removal);
        Files.delete(structure);
        Files.delete(structureTag);
        Files.delete(post);
        for (var path : hidden) Files.delete(path);
        Files.delete(zombie);
        Files.delete(shaped);
        reload(owner);
        playerOne.inventory.setInventorySlotContents(0, new ItemStack(Item.ingotCopper));
        progress.flush(client::receive);
        other.flush(second::receive);
        if (!client.completed(copper) || second.completed(copper) || !copper.equals(client.pollToast())
                || !rollZombie() || !plainSpawns(plain).getMobsToSpawn(MobCategory.CREATURE).unwrap().isEmpty()
                || !startupDefinitions.equals(CraftingPacks.manifest())
                || !net.minecraft.world.item.crafting.RecipePropertySet.current(
                        net.minecraft.world.item.crafting.RecipePropertySet.BREWING_INPUT).test(new ItemStack(Item.potion)))
            throw new AssertionError("History, loot binding or spawn cache not restored");
        if (client.count(craft) != 0 || CraftingPacks.recipeId(oldRecipe) != null
                || !StructureRules.spawns(index, 2, 2, 2, "animal", List.of()).isEmpty())
            throw new AssertionError("Stale structure or recipe index");
        var secondRecipe = Identifier.parse("example:shapeless");
        AdvancementChecks.craft(playerOne, secondRecipe);
        progress.flush(client::receive);
        if (client.completed(craft) || client.count(craft) != 1) throw new AssertionError("Removed criterion restored");
        HighwayResourceReload.close(owner);
        HighwayResourceReload.open(owner, save);
        if (!BiomeEdits.plan(plain).features().isEmpty()) throw new AssertionError("Generation plan persisted after reopen");
        HighwayResourceReload.close(owner);
        if (!recipes.equals(manager) || !slots.equals(furnace) || !before.equals(ItemState.read(output))
                || !original.equals(ItemState.read(zinc))) throw new AssertionError("Lost native startup state");
        System.out.println("Reloaded game data 100 times and verified rollback");
    }

    private static boolean rollZombie() {
        return LootPacks.rollEntity(Identifier.parse("example:entities/zombie"),
                new LootParams.Builder(null)
                        .withParameter(LootContextParams.ORIGIN, Vec3.createVectorHelper(0, 0, 0))
                        .create(LootContextParamSets.CHEST),
                new Random(1)).isPresent();
    }
}

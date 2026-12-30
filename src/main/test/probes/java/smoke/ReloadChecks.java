package smoke;

import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ReloadableServerResources;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ModifierDiagnostics;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

final class ReloadChecks {
    static boolean failConstructor;
    private static final String OFF = """
            {"fish:conditions":[{"type":"fish:mod_loaded","modid":"missing"}]}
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
        var modifier = file(data, "example/fish/biome_modifier/plain_ore");
        Files.writeString(modifier, """
                {"type":"fish:add_features","biomes":"example:plain","features":"example:ore","step":"raw_generation"}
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
        reload(owner);
        current = List.copyOf(manager);
        currentSlots = Map.copyOf(furnace);
        Files.delete(ingredient);
        var shaped = file(data, "example/recipe/shaped");
        Files.writeString(shaped, OFF);
        reject(owner, "example:shaped");
        if (!current.equals(manager) || !currentSlots.equals(furnace) || !HighwayResourceReload.requiresTagSync())
            throw new AssertionError("Failed advancement validation changed recipes or tags");

        var progress = new AdvancementPacks.Progress();
        var other = new AdvancementPacks.Progress();
        var client = new AdvancementSync();
        var second = new AdvancementSync();
        var messages = new ArrayList<String>();
        var copper = Identifier.parse("example:copper");
        progress.obtained(Item.ingotCopper, messages::add);
        var craft = Identifier.parse("example:craft");
        var first = Identifier.parse("example:shaped");
        var oldRecipe = manager.stream().filter(r -> first.equals(CraftingPacks.recipeId(r))).findFirst().orElseThrow();
        progress.crafted(oldRecipe, messages::add);
        progress.flush(client::receive);
        other.flush(second::receive);
        if (!client.completed(copper) || second.completed(copper)) throw new AssertionError("Mixed player progress");
        var hidden = new ArrayList<Path>();
        for (var id : AdvancementPacks.order())
            hidden.add(Files.writeString(file(data, id.getNamespace() + "/advancement/" + id.getPath()), OFF));
        var zombie = file(data, "example/loot_table/entities/zombie");
        Files.writeString(zombie, OFF);
        var structure = file(data, "example/fish/structure_modifier/post");
        var structureTag = file(data, "example/tags/worldgen/structure/houses");
        Files.writeString(structureTag, "{\"values\":[\"example:post\"]}");
        Files.writeString(structure, """
                {"type":"fish:add_spawns","structures":"#example:houses",
                 "spawners":{"type":"minecraft:pig","weight":4,"minCount":1,"maxCount":2}}
                """);
        reject(owner, "minecraft:worldgen/structure]: [example:post]");
        var post = file(data, "example/worldgen/structure/post");
        Files.writeString(post, """
                {"processors":"example:paint","size":1,"start_pool":"example:start","step":0}
                """);
        var box = new StructureIndex.Box(0,0,0,4,4,4);
        var index = new StructureIndex(List.of(new StructureIndex.Reference(Identifier.parse("example:post"), box, List.of(box))));
        var plain = Identifier.parse("example:plain");
        var plan = BiomeEdits.plan(plain);
        Files.writeString(modifier, """
                {"type":"fish:add_spawns","biomes":"example:plain",
                 "spawners":{"type":"minecraft:pig","weight":4,"minCount":1,"maxCount":2}}
                """);
        reload(owner);
        progress.flush(client::receive);
        other.flush(second::receive);
        if (!AdvancementPacks.order().isEmpty() || client.count(copper) != 0 || client.pollToast() != null
                || second.visibilityRevision() == 0 || !HighwayResourceReload.requiresDefinitionSync()
                || CraftingPacks.result(Identifier.parse("example:shaped")) != null)
            throw new AssertionError("Deleted recipes or advancement progress still visible");
        if (rollZombie() || plan.features().isEmpty() || !plan.equals(BiomeEdits.plan(plain))
                || BiomeEdits.spawns(plain, EntityAnimal.class, List.of()).size() != 1)
            throw new AssertionError("Wrong live spawn, generation or loot version");
        var diagnostics = ModifierDiagnostics.of(Packet.class).execute("inspect", "example:plain_ore");
        if (diagnostics.stream().noneMatch(line -> line.contains("requires_world_restart") && line.contains("example:ore"))
                || StructureRules.spawns(index, 2, 2, 2, "animal", List.of()).size() != 1)
            throw new AssertionError("Structure or restart diagnostics " + diagnostics);
        Files.delete(structure);
        Files.delete(structureTag);
        Files.delete(post);
        for (var path : hidden) Files.delete(path);
        Files.delete(zombie);
        Files.delete(shaped);
        Files.delete(modifier);
        reload(owner);
        progress.obtained(Item.ingotCopper, messages::add);
        progress.flush(client::receive);
        other.flush(second::receive);
        if (!client.completed(copper) || second.completed(copper) || client.pollToast() != null || !messages.isEmpty()
                || !rollZombie() || !BiomeEdits.spawns(plain, EntityAnimal.class, List.of()).isEmpty()
                || !startupDefinitions.equals(CraftingPacks.manifest())
                || !net.minecraft.world.item.crafting.RecipePropertySet.current(
                        net.minecraft.world.item.crafting.RecipePropertySet.BREWING_INPUT).test(new ItemStack(Item.potion)))
            throw new AssertionError("History, loot binding or spawn cache not restored");
        if (client.count(craft) != 1 || CraftingPacks.recipeId(oldRecipe) != null
                || !StructureRules.spawns(index, 2, 2, 2, "animal", List.of()).isEmpty())
            throw new AssertionError("Stale structure or recipe index");
        var secondRecipe = Identifier.parse("example:shapeless");
        progress.crafted(manager.stream().filter(r -> secondRecipe.equals(CraftingPacks.recipeId(r))).findFirst().orElseThrow(),
                messages::add);
        progress.flush(client::receive);
        if (!client.completed(craft) || !messages.equals(List.of("Copper work"))) throw new AssertionError("Retained criterion");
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

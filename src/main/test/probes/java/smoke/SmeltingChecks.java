package smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.WorkbenchRules;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.WorkbenchBlock;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import net.minecraft.Block;
import net.minecraft.BlockFurnace;
import net.minecraft.FurnaceRecipes;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.TileEntityFurnace;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Real R196 smelting and slot logic, with just the world lookup replaced. */
final class SmeltingChecks {
    static void technology() throws Exception {
        var owner = new Object();
        var root = Path.of("technology");
        var data = root.resolve("datapacks/test/data");
        var recipes = Files.createDirectories(data.resolve("example/recipe"));
        Files.writeString(Files.createDirectories(data.resolve("mite/data_maps/item")).resolve("fuel.json"), """
                {"values":{"example:zinc":{"burn_time":90000,"heat_level":5}}}
                """);
        Files.writeString(recipes.resolve("titanium.json"), """
                {"type":"minecraft:smelting","ingredient":"example:tin","fish:heat_level":5,
                 "result":{"id":"example:titanium","components":{"minecraft:custom_name":"Refined",
                 "minecraft:custom_model_data":{"floats":[2.5],"strings":["metal"]}}}}
                """);
        Files.writeString(recipes.resolve("bench.json"), """
                {"type":"minecraft:crafting_shapeless","ingredients":[
                 {"neoforge:ingredient_type":"neoforge:components","items":"example:titanium",
                  "components":{"minecraft:custom_model_data":{"floats":[2.5],"strings":["metal"]}}},
                 "minecraft:stick"],
                 "result":{"id":"example:bench"}}
                """);
        var hammer = recipes.resolve("hammer.json");
        String tool = """
                {"type":"minecraft:crafting_shaped","pattern":["TT"," S"],
                 "key":{"T":"example:titanium","S":"minecraft:stick"},
                 "fish:workbench_tier":"example:titanium","result":{"id":"example:hammer","components":{"minecraft:lore":["Forged"],"!minecraft:custom_name":{}}}}
                """;
        Files.writeString(hammer, tool);
        HighwayResourceReload.open(owner, root);
        try {
            var kiln = (BlockFurnace)BuiltInRegistries.BLOCK.getValueOrThrow(Identifier.parse("example:kiln"));
            var lit = (BlockFurnace)BuiltInRegistries.BLOCK.getValueOrThrow(Identifier.parse("example:lit_kiln"));
            if (kiln.getActiveBlockID() != lit.blockID || lit.getIdleBlockID() != kiln.blockID)
                throw new AssertionError("Furnace state pair");
            var furnace = new TileEntityFurnace() {
                @Override public BlockFurnace getFurnaceBlock() { return kiln; }
            };
            var fuel = new ItemStack(BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:zinc")));
            var input = new ItemStack(BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:tin")));
            furnace.setInventorySlotContents(0, input);
            if (!furnace.canInsertItem(1, fuel, 2) || furnace.getItemHeatLevel(fuel) != 5
                    || furnace.getItemBurnTime(fuel) != 90000) throw new AssertionError("Fuel");
            var namedFuel = net.minecraft.world.item.component.CookingFuel.CODEC.parse(
                    com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("""
                    {"burn_time":"minecraft:cooking/time_coal","speed_multiplier":"minecraft:cooking/fast_speed_multiplier"}
                    """)).getOrThrow();
            if (namedFuel.resolvedBurnTime() != 1600 || namedFuel.resolvedSpeedMultiplier() != 2)
                throw new AssertionError("Named cooking providers");
            furnace.smeltItem(4);
            furnace.smeltItem(6);
            if (furnace.getOutputItemStack() != null || input.stackSize != 1) throw new AssertionError("Heat limits");
            furnace.smeltItem(furnace.getItemHeatLevel(fuel));
            var metal = furnace.getOutputItemStack();
            if (metal == null || metal.getItem() != BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:titanium")))
                throw new AssertionError("Hot smelt");
            if (!"Refined".equals(((MutableDataComponentHolder)metal).get(DataComponents.CUSTOM_NAME).getString()))
                throw new AssertionError("Smelting stripped result components");
            var bench = (WorkbenchBlock)BuiltInRegistries.BLOCK.getValueOrThrow(Identifier.parse("example:bench"));
            var stick = new ItemStack(Item.stick);
            var benchRecipe = match("bench", metal, stick);
            var unmarked = new net.minecraft.InventoryCrafting(null, 3, 3);
            unmarked.setInventory(new ItemStack[]{new ItemStack(metal.getItem()), stick, null, null, null, null, null, null, null});
            if (benchRecipe.matches(unmarked, null)) throw new AssertionError("Ignored component predicate");
            var recipe = match("hammer", metal, metal.copy(), null, null, stick);
            var required = recipe.getMaterialToCheckToolBenchHardnessAgainst();
            if (required != bench.tier().material() || !WorkbenchRules.meets(bench.tier().material(), required)
                    || WorkbenchRules.meets(net.minecraft.Material.iron, required) || WorkbenchRules.meets(null, required))
                throw new AssertionError("Workbench gating");
            var tile = new TileEntityFurnace();
            tile.heat_level = 5;
            tile.furnaceBurnTime = 80000;
            tile.currentItemBurnTime = 90000;
            var tag = new net.minecraft.NBTTagCompound();
            tile.writeToNBT(tag);
            tile = new TileEntityFurnace();
            tile.readFromNBT(tag);
            if (tile.heat_level != 5 || tile.furnaceBurnTime != 80000 || tile.currentItemBurnTime != 90000)
                throw new AssertionError("Furnace save");
            Files.writeString(hammer, tool.replace("example:titanium\",\"result", "example:missing\",\"result"));
            try {
                ReloadChecks.reload(owner);
                throw new AssertionError("Missing tier accepted");
            } catch (java.io.IOException | IllegalArgumentException expected) {
                if (match("hammer", metal, metal.copy(), null, null, stick) != recipe)
                    throw new AssertionError("Lost recipe after failed reload");
            }
            Files.writeString(hammer, tool);
            var grid = new net.minecraft.InventoryCrafting(null, 3, 3);
            grid.setInventory(new ItemStack[]{metal, metal.copy(), null, null, stick, null, null, null, null});
            var crafted = net.minecraft.CraftingManager.getInstance().findMatchingRecipe(grid, null, null);
            if (crafted == null || crafted.recipe != recipe) throw new AssertionError("Workbench dispatch");
            var expectedLore = new DataComponents.ItemLore(java.util.List.of(net.minecraft.network.chat.Component.literal("Forged")));
            var output = (MutableDataComponentHolder) crafted.item_stack;
            if (!expectedLore.equals(output.get(DataComponents.LORE)) || output.has(DataComponents.CUSTOM_NAME))
                throw new AssertionError("Crafting stripped result components");
            output.remove(DataComponents.LORE);
            if (!expectedLore.equals(((MutableDataComponentHolder) recipe.getCraftingResult(grid).item_stack).get(DataComponents.LORE)))
                throw new AssertionError("Shared crafting result");
            var check = RecipeManager.createCheck(RecipeType.SMELTING);
            var sand = new SingleRecipeInput(new ItemStack(Block.sand, 4), 1);
            var nativeSand = check.getRecipeFor(sand, null).orElseThrow();
            if (nativeSand.value().assemble(sand).itemID != Block.sandStone.blockID ||
                    nativeSand.value().consumption(sand, 0) != 4 ||
                    RecipeManager.current().getAllRecipesFor(RecipeType.CRAFTING).stream()
                            .noneMatch(h -> h.value().nativeRecipe() != null && h.value().width() > 0))
                throw new AssertionError("Native index missing");
            var manager = RecipeManager.current();
            if (!manager.byOutput(new ItemStack(Block.sandStone).getItem()).contains(nativeSand))
                throw new AssertionError("Missing low-heat output");
            var bricks = new ItemStack(Item.brick);
            int limit = Math.min(bricks.getMaxStackSize(),furnace.getInventoryStackLimit());
            bricks.stackSize = limit-1;
            var clay = new ItemStack(Item.clay,4);
            var batch = new SmeltingContext(clay,2,kiln,bricks,limit).plan(manager);
            if (!batch.ready() || batch.consumption()!=1 || batch.result().stackSize!=1)
                throw new AssertionError("Clay preview " + batch);
            furnace.setInventorySlotContents(0,clay);
            furnace.setInventorySlotContents(2,bricks);
            furnace.smeltItem(2);
            if (clay.stackSize!=3 || bricks.stackSize!=limit) throw new AssertionError("Clay execution");
            var plan = CraftingPlan.evaluate(new CraftingInput(grid),null).orElseThrow();
            if (!plan.matches(grid) || plan.consumption(0)!=1 || plan.recipeId().isEmpty())
                throw new AssertionError("Crafting plan");
            var file = data.resolve(nativeSand.id().getNamespace() + "/recipe/" + nativeSand.id().getPath() + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, "{\"type\":\"fish:remove\"}");
            ReloadChecks.reload(owner);
            if (check.getRecipeFor(sand, null).isPresent() || FurnaceRecipes.smelting().getSmeltingResult(sand.item(), 1) != null)
                throw new AssertionError("Disabled sand still available");
            Files.delete(file);
            ReloadChecks.reload(owner);
            if (!check.getRecipeFor(sand, null).orElseThrow().id().equals(nativeSand.id()))
                throw new AssertionError("Recipe not restored");
            System.out.println("Technology chain verified");
        } finally {
            HighwayResourceReload.close(owner);
        }
    }

    private static net.minecraft.IRecipe match(String output, ItemStack... inputs) {
        var item = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:" + output));
        var grid = new net.minecraft.InventoryCrafting(null, 3, 3);
        grid.setInventory(java.util.Arrays.copyOf(inputs, 9));
        for (int i = 0; i < item.num_recipes; i++) {
            var recipe = item.recipes[i];
            if (recipe.matches(grid, null) && recipe.getCraftingResult(grid).item_stack.getItem() == item) return recipe;
        }
        throw new AssertionError("Cannot craft " + output);
    }

    static void conflict() {
        var recipes = FurnaceRecipes.smelting();
        var custom = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot"));
        var original = new ItemStack(Item.stick);
        recipes.addSmelting(custom.itemID, original);
        BuiltInRegistries.freeze();
        if (recipes.getSmeltingResult(new ItemStack(custom), -1) != original
                || !recipes.doesSmeltingRecipeExistFor(new ItemStack(Item.ingotCopper)))
            throw new AssertionError("Expected native tie winner and other tag members");
        System.out.println("Furnace conflict resolved");
    }

    @SuppressWarnings("unchecked")
    static void marked(boolean preferred) {
        var input = new ItemStack(Item.ingotCopper);
        var recipes = FurnaceRecipes.smelting();
        if (recipes.getSmeltingResult(input, 2).getItem() != Item.copperNugget)
            throw new AssertionError("Unmarked copper matched component filter");
        var key = (net.minecraft.core.component.DataComponentType<Boolean>)
                BuiltInRegistries.DATA_COMPONENT_TYPE.getValueOrThrow(Identifier.parse("example:maintenance"));
        ((net.minecraft.core.component.MutableDataComponentHolder)(Object)input).set(key, true);
        var expected = preferred ? Item.stick : Item.copperNugget;
        var match = net.minecraft.world.item.crafting.RecipeManager.current().getRecipeFor(
                net.minecraft.world.item.crafting.RecipeType.SMELTING,
                new net.minecraft.world.item.crafting.SingleRecipeInput(input), null).orElseThrow();
        if (match.value().result().getItem() != expected || recipes.getSmeltingResult(input, 2).getItem() != expected)
            throw new AssertionError("Component priority mismatch");
    }

    static void verify() {
        var recipes = FurnaceRecipes.smelting();
        var custom = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot"));
        for (Item item : new Item[]{custom, Item.ingotCopper}) {
            var input = new ItemStack(item, 2);
            if (!recipes.doesSmeltingRecipeExistFor(input) || recipes.getSmeltingResult(input, -1) == null
                    || recipes.getSmeltingResult(input, 1) != null || recipes.getSmeltingResult(input, 4) == null)
                throw new AssertionError("Unexpected furnace lookup for " + item.itemID);

            var furnace = new TileEntityFurnace() {
                @Override public BlockFurnace getFurnaceBlock() { return (BlockFurnace) Block.furnaceIdle; }
            };
            furnace.setInventorySlotContents(0, input);
            furnace.smeltItem(1);
            if (input.stackSize != 2 || furnace.getOutputItemStack() != null) throw new AssertionError("Cold furnace");
            furnace.smeltItem(2);
            var output = furnace.getOutputItemStack();
            if (input.stackSize != 1 || output.getItem() != Item.copperNugget || output.stackSize != 2)
                throw new AssertionError("Incorrect furnace yield");
            int max = Math.min(furnace.getInventoryStackLimit(), output.getMaxStackSize());
            output.stackSize = max - 1;
            furnace.smeltItem(2);
            if (input.stackSize != 1 || output.stackSize != max - 1) throw new AssertionError("Output overflow");
            output.stackSize = max - 2;
            furnace.smeltItem(2);
            if (furnace.getInputItemStack() != null || output.stackSize != max) throw new AssertionError("Exact fit");
        }
        if (recipes.getSmeltingResult(new ItemStack(Block.sand, 3), 1) != null
                || recipes.getSmeltingResult(new ItemStack(Block.sand, 4), 1).itemID != Block.sandStone.blockID
                || recipes.getSmeltingResult(new ItemStack(Block.sand, 4), 2).itemID != Block.glass.blockID
                || TileEntityFurnace.getHeatLevelRequired(Block.oreAdamantium.blockID) != 4)
            throw new AssertionError("Native furnace rules changed");
        System.out.println("Generated smelting verified");
    }
}

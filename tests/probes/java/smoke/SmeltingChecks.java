package smoke;

import net.minecraft.Block;
import net.minecraft.BlockFurnace;
import net.minecraft.FurnaceRecipes;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.TileEntityFurnace;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Real R196 smelting and slot logic, with just the world lookup replaced. */
final class SmeltingChecks {
    static void conflict() {
        var recipes = FurnaceRecipes.smelting();
        var custom = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot"));
        var original = new ItemStack(Item.stick);
        recipes.addSmelting(custom.itemID, original);
        int before = net.minecraft.CraftingManager.getInstance().getRecipeList().size();
        try {
            BuiltInRegistries.freeze();
            throw new AssertionError("Overwrote existing furnace input");
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains("example:smelt_copper")
                    || !expected.getCause().getMessage().contains("Existing furnace input example:copper_ingot")) throw expected;
        }
        if (recipes.getSmeltingResult(new ItemStack(custom), -1) != original
                || recipes.doesSmeltingRecipeExistFor(new ItemStack(Item.ingotCopper))
                || net.minecraft.CraftingManager.getInstance().getRecipeList().size() != before)
            throw new AssertionError("Failed batch changed recipes");
        System.out.println("Furnace conflict rejected");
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

package smoke;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.DataMapLoader;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;

import static net.minecraft.core.registries.BuiltInRegistries.*;

public final class MiteMapChecks {
    public static int base;
    public static final Random RANDOM = new Random() {
        @Override public int nextInt(int bound) {
            if (bound <= 0) throw new AssertionError("Invalid worm odds");
            return 0;
        }
    };

    static void verify() throws Exception {
        var root = Path.of("mite-rules");
        var maps = root.resolve("datapacks/test/data/mite/data_maps");
        var items = Files.createDirectories(maps.resolve("item"));
        var blocks = Files.createDirectories(maps.resolve("block"));
        var tags = maps.getParent().resolveSibling("minecraft/tags");
        Files.writeString(Files.createDirectories(tags.resolve("item")).resolve("beacon_payment_items.json"),
                "{\"values\":[\"minecraft:iron_ingot\",\"minecraft:stick\"]}");
        Files.writeString(Files.createDirectories(tags.resolve("block")).resolve("beacon_base_blocks.json"),
                "{\"values\":[\"minecraft:iron_block\",\"minecraft:chest\"]}");
        var compost = items.resolve("compostable.json");
        var apple = ITEM.getKey(Item.appleRed);
        var tool = (ItemTool)Item.pickaxeIron;
        float speed = tool.getMaterialHarvestEfficiency();
        int nutrition = Item.appleRed.getNutrition();
        var zinc = ITEM.getValueOrThrow(Identifier.parse("example:zinc"));
        var lantern = Item.getItem(Block.pumpkinLantern);
        Files.writeString(compost, """
                {"values":{"%s":{"composting_value":0},
                  "%s":{"composting_value":1.5,"byproducts":["%s","%s"]},
                  "minecraft:mushroom_stew":{"composting_value":1},
                  "example:zinc":{"composting_value":0.5,"byproducts":[]}}}
                """.formatted(apple, ITEM.getKey(lantern), ITEM.getKey(Item.bowlEmpty), ITEM.getKey(Item.melonSeeds)));
        Files.writeString(blocks.resolve("beacon_base.json"), """
                {"values":{"minecraft:stone":true,"%s":false}}
                """.formatted(BLOCK.getKey(Block.blockIron)));
        Files.writeString(items.resolve("beacon_payment.json"), """
                {"values":{"example:zinc":true,"%s":false}}
                """.formatted(ITEM.getKey(Item.ingotIron)));
        Files.writeString(items.resolve("recycling.json"), """
                {"values":{"example:zinc":{"result":"minecraft:stick","count":2,"heat_level":2},
                   "example:copper_ingot":{"result":"minecraft:stick","heat_level":5}}}
                """);
        Files.writeString(items.resolve("nutrition.json"), """
                {"values":{"%s":{"nutrition":7,"satiation":6}}}
                """.formatted(apple));
        Files.writeString(items.resolve("shelf_life.json"), """
                {"values":{"%s":24000}}
                """.formatted(apple));
        Files.writeString(items.resolve("tool_material.json"), """
                {"values":{"%s":{"harvest_level":8,"harvest_efficiency":12.5}}}
                """.formatted(ITEM.getKey(tool)));
        var owner = new Object();
        HighwayResourceReload.open(owner, root);
        try {
            if (Item.appleRed.getNutrition() != 7 || Item.appleRed.getSatiation(null) != 6
                    || ITEM.wrapAsHolder(Item.appleRed).getData(MiteDataMaps.SHELF_LIFE) != 24000
                    || ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)
                            new ItemStack(Item.appleRed)).getEntityLifespan(null) != 24000
                    || tool.getMaterialHarvestEfficiency() != 12.5F || tool.getMaterialHarvestLevel() != 8)
                throw new AssertionError("Item stats");
            checkWire(MiteDataMaps.COMPOSTABLE, ITEM.getDataMap(MiteDataMaps.COMPOSTABLE).values());
            checkWire(MiteDataMaps.RECYCLING, ITEM.getDataMap(MiteDataMaps.RECYCLING).values());
            checkWire(MiteDataMaps.BEACON_BASE, BLOCK.getDataMap(MiteDataMaps.BEACON_BASE).values());
            checkWire(MiteDataMaps.BEACON_PAYMENT, ITEM.getDataMap(MiteDataMaps.BEACON_PAYMENT).values());
            checkWire(MiteDataMaps.NUTRITION, ITEM.getDataMap(MiteDataMaps.NUTRITION).values());
            checkWire(MiteDataMaps.TOOL_MATERIAL, ITEM.getDataMap(MiteDataMaps.TOOL_MATERIAL).values());
            checkWire(MiteDataMaps.SHELF_LIFE, ITEM.getDataMap(MiteDataMaps.SHELF_LIFE).values());
            chest(lantern, zinc);
            beacon(zinc, true);
            recycle(zinc);
            for (String invalid : new String[]{"\"composting_value\":0.001",
                    "\"composting_value\":1,\"byproducts\":[\"missing:item\"]"}) {
                Files.writeString(compost, "{\"values\":{\"example:zinc\":{" + invalid + "}}}");
                try {
                    DataMapLoader.reload();
                    throw new AssertionError("Accepted " + invalid);
                } catch (IOException expected) {
                    if (!expected.getMessage().contains("compostable.json")) throw expected;
                }
                if (new ItemStack(Item.appleRed).canBeCompostedByWorms()) throw new AssertionError("Lost old map");
            }
            Files.delete(compost);
            Files.delete(items.resolve("beacon_payment.json"));
            Files.delete(blocks.resolve("beacon_base.json"));
            Files.delete(items.resolve("recycling.json"));
            DataMapLoader.reload();
            beacon(zinc, false);
            if (!new ItemStack(Item.appleRed).canBeCompostedByWorms()
                    || FurnaceRecipes.smelting().doesSmeltingRecipeExistFor(new ItemStack(zinc)))
                throw new AssertionError("Map-only reload retained rules");
        } finally {
            HighwayResourceReload.close(owner);
        }
        if (tool.getMaterialHarvestEfficiency() != speed || Item.appleRed.getNutrition() != nutrition
                || ITEM.wrapAsHolder(Item.appleRed).getData(MiteDataMaps.SHELF_LIFE) != null)
            throw new AssertionError("MITE rules leaked across sessions");
        System.out.println("MITE data maps verified");
    }

    private static <R, T> void checkWire(DataMapType<R, T> type, Iterable<T> values) {
        var codec = type.networkCodec();
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        for (var value : values) {
            var wire = codec.encodeStart(ops, value).getOrThrow();
            if (!value.equals(codec.parse(ops, wire).getOrThrow())) throw new AssertionError(type.id());
        }
    }

    private static void chest(Item lantern, Item zinc) throws Exception {
        var line = ReferenceFileWriter.class.getDeclaredMethod("getItemCompostingLine", ItemStack.class);
        line.setAccessible(true);
        var text = (String)line.invoke(null, new ItemStack(lantern));
        if (!text.contains("1.5 + " + Item.bowlEmpty.getNameForReferenceFile() + " + " + Item.melonSeeds.getNameForReferenceFile()))
            throw new AssertionError(text);
        var stew = new ItemStack(Item.bowlMushroomStew);
        if (!MiteDataMaps.item(stew.itemID, MiteDataMaps.COMPOSTABLE).byproductsFor(stew).equals(List.of(Item.bowlEmpty)))
            throw new AssertionError("Omitted byproducts lost the bowl");
        if (new ItemStack(Item.appleRed).canBeCompostedByWorms() || !new ItemStack(zinc).canBeCompostedByWorms())
            throw new AssertionError("Worm selection");
        var chest = new TileEntityChest();
        chest.setInventorySlotContents(0, new ItemStack(Item.wormRaw));
        chest.setInventorySlotContents(1, new ItemStack(lantern));
        for (int i = 2; i < chest.getSizeInventory(); i++) chest.setInventorySlotContents(i, new ItemStack(Item.stick));
        chest.checkForWormComposting();
        if (count(chest, lantern) != 1 || count(chest, Item.bowlEmpty) != 0)
            throw new AssertionError("Partial compost in full chest");
        chest.setInventorySlotContents(2, null);
        chest.setInventorySlotContents(3, null);
        chest.checkForWormComposting();
        if (count(chest, lantern) != 0 || count(chest, Item.bowlEmpty) != 1 || count(chest, Item.melonSeeds) != 1
                || count(chest, Item.manure) != 1 || count(chest, Item.getItem(Block.torchWood)) != 0)
            throw new AssertionError("Custom byproducts");
        chest.setInventorySlotContents(4, new ItemStack(zinc));
        chest.checkForWormComposting();
        if (count(chest, Item.manure) != 2 || count(chest, zinc) != 0)
            throw new AssertionError("Fractional compost");
    }

    private static int count(TileEntityChest chest, Item item) {
        int total = 0;
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            var stack = chest.getStackInSlot(i);
            if (stack != null && stack.getItem() == item) total += stack.stackSize;
        }
        return total;
    }

    private static void beacon(Item zinc, boolean mapped) throws Exception {
        var beacon = new TileEntityBeacon();
        var ctor = Class.forName("net.minecraft.SlotBeacon").getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        var slot = (Slot)ctor.newInstance(null, beacon, 0, 0, 0);
        for (var item : new Item[]{zinc, Item.ingotIron, Item.diamond, Item.stick}) {
            var stack = new ItemStack(item);
            boolean expected = item == Item.diamond || item == Item.stick || (item == zinc) == mapped;
            if (slot.isItemValid(stack) != expected || beacon.isItemValidForSlot(0, stack) != expected)
                throw new AssertionError("Beacon payment " + ITEM.getKey(item));
        }
        var update = TileEntityBeacon.class.getDeclaredMethod("updateState");
        update.setAccessible(true);
        beacon.yCoord = 1;
        for (var block : new Block[]{Block.stone, Block.blockIron, Block.blockCopper, Block.chest}) {
            base = block.blockID;
            update.invoke(beacon);
            boolean expected = block == Block.blockCopper || block == Block.chest || (block == Block.stone) == mapped;
            if (beacon.getLevels() != (expected ? 1 : 0)) throw new AssertionError("Beacon base " + BLOCK.getKey(block));
        }
    }

    private static void recycle(Item zinc) {
        var furnace = new TileEntityFurnace() {
            @Override public BlockFurnace getFurnaceBlock() { return (BlockFurnace)Block.furnaceIdle; }
        };
        var input = new ItemStack(zinc, 2);
        if (!furnace.canInsertItem(0, input, 1)) throw new AssertionError("Recycling input");
        furnace.setInventorySlotContents(0, input);
        furnace.smeltItem(1);
        if (input.stackSize != 2) throw new AssertionError("Cold recycling");
        furnace.smeltItem(2);
        var out = furnace.getOutputItemStack();
        if (input.stackSize != 1 || out == null || out.getItem() != Item.stick || out.stackSize != 2)
            throw new AssertionError("Recycling result");
        out.stackSize = out.getMaxStackSize() - 1;
        furnace.smeltItem(2);
        if (input.stackSize != 1 || out.stackSize != out.getMaxStackSize() - 1)
            throw new AssertionError("Recycling overflow");
        var copper = new ItemStack(ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot")));
        if (FurnaceRecipes.smelting().getSmeltingResult(copper, 2).getItem() != Item.copperNugget)
            throw new AssertionError("Recycling shadowed recipe");
    }
}

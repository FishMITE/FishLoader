package smoke;

import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MissingRegistryEntryException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Write and reload compressed game NBT in separate Knot processes with deliberately different slots. */
public final class HighwaySaveProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwaySaveProbe$Target", args, "server".equals(args[0]));
    }

    private static final class Ingot extends Item {
        Ingot() { super("probe", 1); }
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
    }

    public static final class Target {
        public static void main(String[] args) throws Exception {
            boolean write = "write".equals(args[1]);
            boolean missing = "missing".equals(args[1]);
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            if (!write) {
                Highway.registerItem(Identifier.parse("probe:tin"), Ingot::new);
                Highway.registerBlock(Identifier.parse("probe:tin_ore"), Ore::new);
            }
            Item copper = missing ? null : Highway.registerItem(Identifier.parse("probe:copper"), Ingot::new);
            Block ore = Highway.registerBlock(Identifier.parse("probe:copper_ore"), Ore::new);
            var reserved = org.moddedmite.fishloader.builtin.highway.api.LegacyBindings.of(Item.class);
            for (int id = 4098; id < 32000; id++) reserved.reserveSlot(id);
            var batch = Highway.batch();
            for (int i = 0; i < 769; i++) batch.item(Identifier.parse("probe:extra_" + i), Ingot::new);
            var wide = batch.item(Identifier.parse("probe:wide"), Ingot::new);
            batch.register();
            BuiltInRegistries.freeze();
            var encoded = new NBTTagCompound();
            new ItemStack(wide.get()).writeToNBT(encoded);
            if (wide.get().itemID < 32768 || ItemStack.loadItemStackFromNBT(encoded).getItem() != wide.get()) {
                throw new AssertionError("Wide stack lost its item slot");
            }
            ItemStackSerialization.requireWorldReady();
            Path path = Path.of(args[2]);
            if (missing) {
                var data = CompressedStreamTools.decompress(Files.readAllBytes(path));
                var original = data.copy();
                var player = new InventoryPlayer(null);
                var before = player.mainInventory[0] = new ItemStack(Item.bed);
                reject(() -> player.readFromNBT(data.getTagList("Inventory")), "probe:copper");
                if (player.mainInventory[0] != before) throw new AssertionError("Cleared live inventory");
                reject(() -> new TileEntityChest().readFromNBT(data.getCompoundTag("Chest")), "probe:copper");
                checkChunkFailure(data.getCompoundTag("Chest"));
                if (!data.equals(original)) throw new AssertionError("Load failure mutated the source");
            } else if (write) {
                if (copper.itemID != 4096) throw new AssertionError("Unexpected writer slot");
                Files.write(path, CompressedStreamTools.compress(save(copper, ore)));
            } else {
                if (copper.itemID != 4097) throw new AssertionError("Expected a changed item slot");
                load(CompressedStreamTools.decompress(Files.readAllBytes(path)), copper, ore);
                checkInvalidIds();
            }
            System.out.println("Highway stack " + args[1] + " verified");
        }

        private static void checkChunkFailure(NBTTagCompound chest) {
            var loader = new IChunkLoader() {
                public Chunk loadChunk(World world, int x, int z) {
                    if (x == 4) {
                        var invalid = new NBTTagCompound();
                        invalid.setString("InhabitedTime", "invalid");
                        invalid.getLong("InhabitedTime");
                        throw new AssertionError("Wrong NBT type silently defaulted to zero");
                    }
                    try {
                        TileEntity.createAndLoadEntity(chest);
                        throw new AssertionError("Missing item accepted");
                    } catch (MissingRegistryEntryException failure) {
                        throw new IllegalStateException("Simulated wrapped entity load", failure);
                    }
                }
                public void saveChunk(World world, Chunk chunk) { throw new AssertionError("Saved broken chunk"); }
                public void saveExtraChunkData(World world, Chunk chunk) {}
                public void chunkTick() {}
                public void saveExtraData() {}
            };
            var provider = new ChunkProviderServer(null, loader, null);
            reject(() -> provider.loadChunk(2, 3), "probe:copper");
            if (provider.chunkExists(2, 3)) throw new AssertionError("Replaced a failed chunk");
            try {
                provider.loadChunk(4, 3);
                throw new AssertionError("Replaced a chunk with invalid NBT");
            } catch (RegistrySerializationException expected) {
                if (!expected.getMessage().contains("Invalid NBT type") || provider.chunkExists(4, 3)) throw expected;
            }
        }

        private static int checksum(String method, Class<?> type, Object value) throws Exception {
            var calculate = AnvilChunkLoader.class.getDeclaredMethod(method, type);
            calculate.setAccessible(true);
            return (int) calculate.invoke(new AnvilChunkLoader(new java.io.File(".")), value);
        }

        private static int dropChecksum(ItemStack stack) throws Exception {
            var drop = new EntityItem(null);
            drop.setEntityItemStack(stack);
            return checksum("calcEntityChecksum", Entity.class, drop);
        }

        private static NBTTagCompound save(Item copper, Block ore) throws Exception {
            var data = new NBTTagCompound();
            var player = new InventoryPlayer(null);
            var stack = new ItemStack(copper, 16);
            var extra = new NBTTagCompound();
            var enchantments = new NBTTagList();
            var enchantment = new NBTTagCompound();
            enchantment.setShort("id", (short) 7);
            enchantment.setShort("lvl", (short) 2);
            enchantments.appendTag(enchantment);
            extra.setTag("ench", enchantments);
            extra.setCompoundTag("nested", new ItemStack(ore).writeToNBT(new NBTTagCompound()));
            stack.setTagCompound(extra);
            player.mainInventory[0] = stack;
            player.mainInventory[4] = new ItemStack(Item.shovelAdamantium).setQuality(EnumQuality.fine)
                    .setItemDamage(12).setAsArtifact();
            player.mainInventory[6] = new ItemStack(Block.cloth, 3, 5);
            player.mainInventory[7] = new ItemStack(Block.bed);
            player.mainInventory[8] = new ItemStack(Item.bed);
            data.setTag("Inventory", player.writeToNBT(new NBTTagList()));
            data.setInteger("Checksum", player.calcChecksum(196));
            data.setInteger("OriginalBlockSlot", ore.blockID);
            var chest = new TileEntityChest();
            chest.setInventorySlotContents(3, new ItemStack(copper, 8));
            chest.setInventorySlotContents(5, new ItemStack(ore, 7));
            var contents = new NBTTagCompound();
            chest.writeToNBT(contents);
            data.setCompoundTag("Chest", contents);
            data.setInteger("ChestChecksum", checksum("calcTileEntityChecksum", TileEntity.class, chest));
            data.setInteger("DropChecksum", dropChecksum(stack));
            var jukebox = new TileEntityRecordPlayer();
            jukebox.func_96098_a(new ItemStack(Item.recordCat));
            var record = new NBTTagCompound();
            jukebox.writeToNBT(record);
            if (record.hasKey("Record") || !record.hasKey("RecordItem")) throw new AssertionError("Jukebox format");
            data.setCompoundTag("Jukebox", record);
            return data;
        }

        private static void load(NBTTagCompound data, Item copper, Block ore) throws Exception {
            if (data.getInteger("OriginalBlockSlot") == ore.blockID) throw new AssertionError("Unchanged block slot");
            var list = data.getTagList("Inventory");
            String[] keys = {"probe:copper", "mite:adamantium_shovel", "minecraft:wool",
                    "minecraft:bed_block", "minecraft:bed"};
            for (int i = 0; i < keys.length; i++) {
                var entry = (NBTTagCompound) list.tagAt(i);
                if (!keys[i].equals(entry.getString("id"))) throw new AssertionError(entry);
            }
            var player = new InventoryPlayer(null);
            player.readFromNBT(list);
            var stack = player.mainInventory[0];
            var tool = player.mainInventory[4];
            var enchantment = (NBTTagCompound) stack.stackTagCompound.getTagList("ench").tagAt(0);
            var nested = ItemStack.loadItemStackFromNBT(stack.stackTagCompound.getCompoundTag("nested"));
            if (stack.getItem() != copper || stack.stackSize != 16 || nested.itemID != ore.blockID
                    || enchantment.getShort("id") != 7 || enchantment.getShort("lvl") != 2
                    || tool.getItemDamage() != 12 || tool.getQuality() != EnumQuality.fine || !tool.isArtifact()
                    || player.mainInventory[6].getItemSubtype() != 5 || player.mainInventory[7].itemID != Block.bed.blockID
                    || player.mainInventory[8].getItem() != Item.bed) throw new AssertionError("Lost stack data");
            if (player.calcChecksum(196) != data.getInteger("Checksum")) throw new AssertionError("Checksum changed");
            if (dropChecksum(stack) != data.getInteger("DropChecksum")) throw new AssertionError("Drop checksum changed");
            var packet = new ByteArrayOutputStream();
            Packet.writeItemStack(stack, new DataOutputStream(packet));
            var input = new DataInputStream(new ByteArrayInputStream(packet.toByteArray()));
            if (input.readInt() != copper.itemID) throw new AssertionError("Changed packet format");
            input.reset();
            if (Packet.readItemStack(input).getItem() != copper) throw new AssertionError("Packet round trip failed");
            stack.stackSize--;
            if (player.calcChecksum(196) == data.getInteger("Checksum")) throw new AssertionError("Ignored count");
            var chest = new TileEntityChest();
            chest.readFromNBT(data.getCompoundTag("Chest"));
            if (checksum("calcTileEntityChecksum", TileEntity.class, chest) != data.getInteger("ChestChecksum")) {
                throw new AssertionError("Chest checksum changed");
            }
            if (chest.getStackInSlot(3).getItem() != copper || chest.getStackInSlot(3).stackSize != 8
                    || chest.getStackInSlot(5).itemID != ore.blockID) throw new AssertionError("Wrong chest contents");
            var jukebox = new TileEntityRecordPlayer();
            jukebox.readFromNBT(data.getCompoundTag("Jukebox"));
            if (jukebox.func_96097_a().getItem() != Item.recordCat) throw new AssertionError("Wrong record");
        }

        private static void checkInvalidIds() {
            var tag = new NBTTagCompound();
            if (ItemStack.loadItemStackFromNBT(tag) != null) throw new AssertionError("Expected empty equipment");
            tag.setByte("Count", (byte) 1);
            reject(() -> ItemStack.loadItemStackFromNBT(tag), "without id");
            tag.setShort("id", (short) 4096);
            reject(() -> ItemStack.loadItemStackFromNBT(tag), "string");
            for (String id : new String[]{"", "stone", ":stone", "probe:", "Bad:Path", "probe:missing"}) {
                tag.setString("id", id);
                reject(() -> ItemStack.loadItemStackFromNBT(tag), id);
            }
            var record = new NBTTagCompound();
            record.setInteger("Record", 4096);
            reject(() -> new TileEntityRecordPlayer().readFromNBT(record), "Record");
            var original = Item.itemsList[4096];
            try {
                Item.itemsList[4096] = Item.bed;
                reject(() -> ItemStackSerialization.name(4096), "4096");
                reject(ItemStackSerialization::requireWorldReady, "4096");
            } finally {
                Item.itemsList[4096] = original;
            }
        }

        private static void reject(Runnable load, String reason) {
            try {
                load.run();
                throw new AssertionError("Unexpected success for " + reason);
            } catch (MissingRegistryEntryException expected) {
                if (!expected.getMessage().contains(reason)) throw expected;
            }
        }
    }
}

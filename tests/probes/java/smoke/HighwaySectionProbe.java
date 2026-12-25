package smoke;

import net.minecraft.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.function.Consumer;

/** Reopen the same region with three different block assignments and a missing mod. */
public final class HighwaySectionProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwaySectionProbe$Target", args, "server".equals(args[0]));
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
        Ore(int id) { super(id, Material.stone, new BlockConstants()); }
    }

    public static final class Target {
        private final File world;
        private final AnvilChunkLoader loader;

        private Target(File world) {
            this.world = world;
            loader = new AnvilChunkLoader(world);
        }

        public static void main(String[] args) throws Exception {
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            String mode = args[1];
            try {
                Highway.registerBlock(Identifier.parse("minecraft:air"), Ore::new);
                throw new AssertionError("Reserved air accepted");
            } catch (IllegalArgumentException expected) {
                if (!expected.getMessage().contains("air")) throw expected;
            }
            if (!mode.equals("write")) Highway.registerBlock(Identifier.parse("probe:tin"), Ore::new);
            if (mode.equals("reload")) Highway.registerBlock(Identifier.parse("probe:silver"), Ore::new);
            var ore = mode.equals("missing") ? null : Highway.registerBlock(Identifier.parse("probe:copper"), Ore::new);
            Registry.register(BuiltInRegistries.BLOCK, "probe:high", new Ore(4095));
            BuiltInRegistries.freeze();
            BlockSerialization.requireWorldReady();
            if (ore != null) System.out.println("Copper block slot " + ore.blockID);
            var probe = new Target(new File(args[2]));
            try {
                BlockReferenceChecks.verify(probe.world, probe.loader, mode, ore);
                switch (mode) {
                    case "write" -> {
                        probe.write(2, ore.blockID);
                        probe.write(3, ore.blockID);
                    }
                    case "missing" -> probe.missing();
                    case "read" -> {
                        var loaded = probe.load(2, ore.blockID);
                        var original = probe.raw(2);
                        probe.corrupt(original);
                        probe.rejectWrite(loaded, ore.blockID);
                        probe.save(loaded);
                        if (!original.getTag("Sections").equals(probe.raw(2).getTag("Sections"))) {
                            throw new AssertionError("Section changed after remapping");
                        }
                    }
                    case "reload" -> {
                        probe.load(2, ore.blockID);
                        probe.load(3, ore.blockID); // Not loaded by the second registration order.
                    }
                    default -> throw new AssertionError(mode);
                }
            } finally {
                RegionFileCache.clearRegionFileReferences();
            }
            System.out.println("Highway section " + mode + " verified");
        }

        private void save(Chunk chunk) throws Exception {
            loader.saveChunk(null, chunk);
            loader.saveExtraData();
        }

        private void write(int x, int slot) throws Exception {
            var chunk = new Chunk(null, x, 3);
            var section = new ExtendedBlockStorage(64, true);
            chunk.getBlockStorageArray()[4] = section;
            chunk.getBlockStorageArray()[15] = new ExtendedBlockStorage(240, true);
            section.setExtBlockID(1, 2, 3, slot);
            section.setExtBlockID(2, 2, 3, 4095);
            section.setExtBlockID(3, 2, 3, 255);
            section.setExtBlockID(4, 2, 3, Block.stone.blockID);
            try {
                section.setExtBlockID(2, 2, 3, 4096);
                throw new AssertionError("Accepted a 13-bit block slot");
            } catch (IllegalArgumentException expected) {
                // The previous value must still be intact.
            }
            if (chunk.getBlockID(2, 66, 3) != 4095 || chunk.getBlockIDOptimized(3 << 4 | 2, 66) != 4095
                    || chunk.getBlockID(3, 66, 3) != 255 || chunk.getBlockIDOptimized(3 << 4 | 2, 32) != 0) {
                throw new AssertionError("Chunk lookup lost block bits or changed empty sections");
            }
            section.setExtBlockMetadata(1, 2, 3, 13);
            section.setExtBlocklightValue(1, 2, 3, 9);
            section.getSkylightArray().set(1, 2, 3, 12);
            var low = section.getBlockLSBArray().clone();
            var high = section.getBlockMSBArray().data.clone();
            save(chunk);
            if (!Arrays.equals(low, section.getBlockLSBArray()) || !Arrays.equals(high, section.getBlockMSBArray().data)) {
                throw new AssertionError("Saving changed live arrays");
            }
            var disk = raw(x);
            var first = section(disk);
            var states = first.getCompoundTag("block_states");
            var empty = (NBTTagCompound) disk.getTagList("Sections").tagAt(1);
            if (first.hasKey("Add") || first.hasKey("BlockData") || states.getIntArray("data").length != 410
                    || empty.getCompoundTag("block_states").hasKey("data")
                    || !"minecraft:air".equals(entry(states, 0).getString("Name"))
                    || !"probe:copper".equals(entry(states, 1).getString("Name"))) throw new AssertionError("Disk palette");
        }

        private NBTTagCompound raw(int x) throws Exception {
            try (var input = RegionFileCache.getChunkInputStream(world, x, 3)) {
                if (input == null) throw new AssertionError("Missing region data");
                return CompressedStreamTools.read(input).getCompoundTag("Level");
            }
        }

        private Chunk load(int x, int slot) throws Exception {
            var chunk = loader.loadChunk(null, x, 3);
            var section = chunk.getBlockStorageArray()[4];
            if (section.isEmpty() || !chunk.getBlockStorageArray()[15].isEmpty()
                    || section.getExtBlockID(1, 2, 3) != slot || section.getExtBlockID(2, 2, 3) != 4095
                    || section.getExtBlockID(3, 2, 3) != 255 || section.getExtBlockID(4, 2, 3) != Block.stone.blockID
                    || section.getExtBlockID(0, 0, 0) != 0 || section.getExtBlockMetadata(1, 2, 3) != 13
                    || section.getExtBlocklightValue(1, 2, 3) != 9 || section.getExtSkylightValue(1, 2, 3) != 12) {
                throw new AssertionError("Lost block, metadata or lighting");
            }
            return chunk;
        }

        private void rejectWrite(Chunk chunk, int slot) throws Exception {
            Block original = Block.blocksList[slot];
            try {
                Block.blocksList[slot] = Block.stone;
                loader.saveChunk(null, chunk);
                throw new AssertionError("Saved a block from a replaced slot");
            } catch (RegistrySerializationException expected) {
                if (!expected.getMessage().contains("slot " + slot) || loader.writeNextIO()) throw expected;
            } finally {
                Block.blocksList[slot] = original;
            }
        }

        private void missing() {
            var provider = new ChunkProviderServer(null, loader, null);
            try {
                provider.loadChunk(2, 3);
                throw new AssertionError("Replaced a broken chunk");
            } catch (RegistrySerializationException expected) {
                if (!expected.getMessage().contains("probe:copper") || provider.chunkExists(2, 3)) throw expected;
            }
        }

        private static NBTTagCompound section(NBTTagCompound level) {
            return (NBTTagCompound) level.getTagList("Sections").tagAt(0);
        }

        private static NBTTagCompound entry(NBTTagCompound states, int index) {
            return (NBTTagCompound) states.getTagList("palette").tagAt(index);
        }

        private void corrupt(NBTTagCompound source) throws Exception {
            BlockReferenceChecks.checkInvalidTicks((change, reason) -> reject(source, change, reason));
            reject(source, l -> l.removeTag("HighwaySectionVersion"), "Version");
            reject(source, l -> l.removeTag("Sections"), "Sections");
            reject(source, l -> l.setInteger("xPos", 3), "coordinates");
            for (String field : new String[]{"Entities", "TileEntities"}) {
                reject(source, l -> l.setInteger(field, l.getInteger(field) + 1), field + " checksum mismatch");
                reject(source, l -> l.setLong(field, 0L), field + " checksum");
            }
            for (String list : new String[]{"EntityData", "TileEntityData"}) {
                reject(source, l -> {
                    var entry = new NBTTagCompound();
                    entry.setString("id", "probe:unknown");
                    l.getTagList(list).appendTag(entry);
                }, "probe:unknown");
            }
            reject(source, l -> {
                var rider = new NBTTagCompound();
                rider.setString("id", "minecraft:zombie");
                var mount = new NBTTagCompound();
                mount.setString("id", "probe:missing_mount");
                rider.setCompoundTag("Riding", mount);
                l.getTagList("EntityData").appendTag(rider);
            }, "probe:missing_mount");
            reject(source, l -> l.removeTag("EntityData"), "EntityData");
            reject(source, l -> l.setInteger("TileEntityData", 0), "TileEntityData");
            reject(source, l -> l.getTagList("Sections").removeTag(1), "mask");
            reject(source, l -> ((NBTTagCompound) l.getTagList("Sections").tagAt(1)).setByte("Y", (byte) 4), "duplicate");
            reject(source, l -> section(l).setByteArray("BlockData", new byte[4096]), "numeric");
            reject(source, l -> section(l).setByteArray("Data", new byte[1]), "2048");
            reject(source, l -> section(l).getByteArray("Data")[0]++, "checksum");
            reject(source, l -> section(l).setInteger("Blocks", section(l).getInteger("Blocks") + 1), "checksum");
            reject(source, l -> section(l).getCompoundTag("block_states").getIntArray("data")[0] |= 7, "index");
            reject(source, l -> section(l).getCompoundTag("block_states").setIntArray("data", new int[1]), "words");
            reject(source, l -> entry(section(l).getCompoundTag("block_states"), 1).setString("Name", "stone"), "stone");
            reject(source, l -> entry(section(l).getCompoundTag("block_states"), 1).setString("Name", "minecraft:air"), "duplicate");
            reject(source, l -> entry(section(l).getCompoundTag("block_states"), 1).setString("Name", "probe:tin"), "checksum");
        }

        private void reject(NBTTagCompound source, Consumer<NBTTagCompound> change, String reason) throws Exception {
            var level = (NBTTagCompound) source.copy();
            change.accept(level);
            var root = new NBTTagCompound();
            root.setCompoundTag("Level", level);
            var before = root.copy();
            var read = AnvilChunkLoader.class.getDeclaredMethod("checkedReadChunkFromNBT",
                    World.class, int.class, int.class, NBTTagCompound.class);
            read.setAccessible(true);
            try {
                read.invoke(loader, null, 2, 3, root);
                throw new AssertionError("Accepted corruption: " + reason);
            } catch (InvocationTargetException error) {
                if (!(error.getCause() instanceof RegistrySerializationException invalid)
                        || !invalid.getMessage().contains(reason)) throw error;
            }
            if (!before.equals(root)) throw new AssertionError("Mutated source on failed load");
        }
    }
}

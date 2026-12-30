package smoke;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import org.moddedmite.fishloader.builtin.highway.game.block.BlockDiagnostics;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MigrationPlan;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldMigration;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldPreview;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldRegistryValidator;
import org.moddedmite.fishloader.builtin.highway.game.serialization.PreviewReport;
import java.nio.file.Files;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import org.moddedmite.fishloader.builtin.highway.game.block.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.block.state.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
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
            if (ore != null) {
                var color = IntegerProperty.create("color", 0, 31);
                ((BlockInitialization) (Object) ore).highway$stateDefinition(
                        new Property<?>[]{IntegerProperty.create("variant", 0, 15)},
                        new Property<?>[]{color});
                Highway.preserveOnItem(ore, color);
            } else {
                var tin = BuiltInRegistries.BLOCK.getValue(Identifier.parse("probe:tin"));
                var hue = IntegerProperty.create("hue", 0, 31);
                ((BlockInitialization) tin).highway$stateDefinition(
                        new Property<?>[]{IntegerProperty.create("variant", 0, 15)},
                        new Property<?>[]{hue, BooleanProperty.create("lit")});
                Highway.preserveOnItem(tin, hue);
            }
            Registry.register(BuiltInRegistries.BLOCK, "probe:high", new Ore(4095));
            var reserved = org.moddedmite.fishloader.builtin.highway.api.LegacyBindings.of(Block.class);
            var reservations = reserved.getClass().getDeclaredField("reserved");
            reservations.setAccessible(true);
            ((java.util.BitSet) reservations.get(reserved)).set(256, 70000);
            var wide = Highway.registerBlockOnly(Identifier.parse("probe:wide"), Ore::new);
            if (wide.blockID != 70000) throw new AssertionError("Expected a wide block");
            if (mode.equals("extended")) {
                var color = IntegerProperty.create("color", 0, 31);
                var facing = IntegerProperty.create("facing", 0, 3);
                var init = (BlockInitialization) (Object) wide;
                init.highway$stateDefinition(new Property<?>[]{facing}, new Property<?>[]{color});
                init.registerDefaultState(init.defaultBlockState().setValue(color, 7));
                var initial = BlockState.of(wide, 1).setValue(color, 0);
                var chunk = new Chunk(null, 2, 3);
                var section = new ExtendedBlockStorage(64, true);
                chunk.getBlockStorageArray()[4] = section;
                var ctor = org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain.TerrainPass.Terrain.class
                        .getDeclaredConstructor(Chunk.class);
                ctor.setAccessible(true);
                var terrain = ctor.newInstance(chunk);
                var access = (WideSection) (Object) section;
                if (access.highway$payloadBytes() != 0) throw new AssertionError("Allocated ordinary section");
                terrain.set(15, 79, 15, initial);
                if (!initial.equals(terrain.get(15, 79, 15))) throw new AssertionError("Terrain lost color");
                var changed = initial.setValue(color, 23);
                var ops = com.mojang.serialization.JsonOps.INSTANCE;
                var providerCodec = net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider.DIRECT_CODEC;
                var provider = providerCodec.parse(ops, com.google.gson.JsonParser.parseString("""
                        {"type":"minecraft:randomized_int","source":{"id":"probe:wide"},
                         "property":"color","values":23}
                        """)).getOrThrow();
                var sampled = provider.getState(null, new net.minecraft.world.level.levelgen.LegacyRandomSource(3),
                        new net.minecraft.core.BlockPos(0, 0, 0));
                if (!sampled.equals(init.defaultBlockState().setValue(color, 23)))
                    throw new AssertionError("Randomized provider lost extended state");
                var encoded = BlockState.CODEC.encodeStart(ops, changed).getOrThrow().getAsJsonObject();
                if (!encoded.get("id").getAsString().equals("probe:wide")
                        || !encoded.getAsJsonObject("properties").get("color").getAsString().equals("23")
                        || !BlockState.CODEC.parse(ops, encoded).getOrThrow().equals(changed))
                    throw new AssertionError("Extended state codec " + encoded);
                encoded.getAsJsonObject("properties").remove("color");
                if (!BlockState.FULL_CODEC.parse(ops, encoded).getOrThrow().equals(changed.setValue(color, 7))
                        || !BlockState.CODEC.encodeStart(ops, init.defaultBlockState()).getOrThrow().isJsonPrimitive()
                        || !BlockState.FULL_CODEC.encodeStart(ops, BlockState.AIR).getOrThrow().isJsonObject())
                    throw new AssertionError("Default block state codec");
                java.util.function.BooleanSupplier apply = () -> chunk.setBlockIDWithMetadata(15, 79, 15,
                        wide.blockID, 1, wide.blockID);
                var pos = new net.minecraft.core.BlockPos(47, 79, 63);
                chunk.isModified = false;
                if (!StateWrite.apply(null, pos, changed, apply) || !chunk.isModified || StateWrite.apply(null, pos, changed, apply))
                    throw new AssertionError("Change detection");
                terrain.set(14, 79, 15, initial);
                if (access.highway$payloadBytes() != 1572) throw new AssertionError("Unexpected palette payload");
                var probe = new Target(new File("extended-world"));
                try {
                    probe.save(chunk);
                    var disk = probe.raw(2);
                    var states = section(disk).getCompoundTag("block_states");
                    if (states.getTagList("palette").tagCount() != 3
                            || !"23".equals(entry(states, 2).getCompoundTag("Properties").getString("color")))
                        throw new AssertionError("Missing named color");
                    var restored = (WideSection) (Object) probe.loader.loadChunk(null, 2, 3).getBlockStorageArray()[4];
                    if (restored.highway$payloadBytes() != 1572 || !restored.highway$state(14, 15, 15).equals(initial)
                            || !restored.highway$state(15, 15, 15).equals(changed))
                        throw new AssertionError("Lost color on reload");
                    probe.reject(disk, l -> entry(section(l).getCompoundTag("block_states"), 2)
                            .getCompoundTag("Properties").setString("color", "24"), "checksum");
                    probe.reject(disk, l -> entry(section(l).getCompoundTag("block_states"), 2)
                            .getCompoundTag("Properties").setString("color", "0"), "duplicate");
                } finally {
                    RegionFileCache.clearRegionFileReferences();
                }
                section.setExtBlockMetadata(15, 15, 15, 3);
                if (!access.highway$state(15, 15, 15).equals(changed.setValue(facing, 3)))
                    throw new AssertionError("Legacy update lost color");
                section.setExtBlockID(15, 15, 15, Block.stone.blockID);
                section.setExtBlockID(15, 15, 15, wide.blockID);
                if (access.highway$state(15, 15, 15).getValue(color) != 7) throw new AssertionError("Stale color");
                System.out.println("Extended section verified");
                return;
            }
            Highway.registerTerrainPass(Identifier.parse("probe:deposit"), (world, terrain) -> {
                if (!terrain.get(15, 79, 15).isAir()) throw new AssertionError("Expected empty terrain");
                terrain.set(15, 79, 15, net.minecraft.world.level.block.state.BlockState.of(wide, 7));
            });
            BuiltInRegistries.freeze();
            BlockSerialization.requireWorldReady();
            if (ore != null) System.out.println("Copper block slot " + ore.blockID);
            var probe = new Target(new File(args[2]));
            try {
                BlockReferenceChecks.verify(probe.world, probe.loader, mode, ore);
                switch (mode) {
                    case "write" -> {
                        var root = new NBTTagCompound();
                        var data = new NBTTagCompound();
                        data.setLong("RandomSeed", 196L);
                        data.setLong("world_creation_time", 0L);
                        data.setInteger("version", 19133);
                        var player = new NBTTagCompound();
                        var items = new NBTTagList();
                        var stack = new NBTTagCompound();
                        BlockItemState.capture(new ItemStack(ore), BlockState.of(ore, 0)).writeToNBT(stack);
                        items.appendTag(stack);
                        player.setTag("EnderItems", items);
                        data.setCompoundTag("Player", player);
                        WorldRegistryValidator.write(data);
                        root.setCompoundTag("Data", data);
                        try (var out = Files.newOutputStream(probe.world.toPath().resolve("level.dat"))) {
                            CompressedStreamTools.writeCompressed(root, out);
                        }
                        probe.write(2, ore.blockID);
                        probe.write(3, ore.blockID);
                    }
                    case "missing" -> {
                        var preview = WorldPreview.open(probe.world.toPath());
                        var cells = preview.chunk(0, 2, 3);
                        if (cells.size() != 1 || !cells.getFirst().name().equals("probe:copper")
                                || cells.getFirst().x() != 33 || cells.getFirst().y() != 66
                                || cells.getFirst().z() != 51 || !"13".equals(cells.getFirst().properties().get("variant")))
                            throw new AssertionError("Wrong missing cell: " + cells);
                        var report = PreviewReport.write(probe.world.toPath(), "0,2,3");
                        if (!Files.readString(report).contains("probe:copper") || report.startsWith(probe.world.toPath()))
                            throw new AssertionError("Missing preview");
                        var plan = new MigrationPlan("probe:rename_v1")
                                .rename(BuiltInRegistries.BLOCK, "probe:copper", "probe:tin")
                                .rename(BuiltInRegistries.ITEM, "probe:copper", "probe:tin")
                                .property("probe:copper", "color", "hue")
                                .value("probe:copper", "color", "0", "23")
                                .added("probe:copper", "lit", "true");
                        var output = probe.world.toPath().resolveSibling("renamed");
                        var reportData = WorldMigration.copy(probe.world.toPath(), output, plan);
                        if (reportData.chunks() != 3 || reportData.changedRecords() < 3
                                || !WorldPreview.open(output).missing().isEmpty())
                            throw new AssertionError("Incomplete migration " + reportData);
                        var migrated = new Target(output.toFile());
                        var chunk = migrated.load(2, BuiltInRegistries.BLOCK.getValue(Identifier.parse("probe:tin")).blockID);
                        var access = (WideSection) (Object) chunk.getBlockStorageArray()[4];
                        var detail = BlockDiagnostics.describe(Identifier.parse("probe:tin"));
                        if (detail.stateCount() != 1024 || !detail.attributes().get(1).keptOnItem()
                                || !BlockDiagnostics.section(chunk.getBlockStorageArray()[4]).extensions().startsWith("palette"))
                            throw new AssertionError("State diagnostics");
                        if (access.highway$state(1, 2, 3).extension() != 47) throw new AssertionError("Wrong converted properties");
                        try (var input = Files.newInputStream(output.resolve("level.dat"))) {
                            var player = CompressedStreamTools.readCompressed(input).getCompoundTag("Data").getCompoundTag("Player");
                            var item = (NBTTagCompound) player.getTagList("EnderItems").tagAt(0);
                            var tin = BuiltInRegistries.BLOCK.getValue(Identifier.parse("probe:tin"));
                            var restored = BlockItemState.restore(tin, ItemStack.loadItemStackFromNBT(item), 0);
                            if (restored.extension() != 46) throw new AssertionError("Carried property migration");
                            if (!"probe:tin".equals(item.getString("id"))) throw new AssertionError("Unmigrated inventory");
                        }
                        try {
                            WorldMigration.inspect(output, plan);
                            throw new AssertionError("Repeated migration");
                        } catch (java.io.IOException expected) {
                            if (!expected.getMessage().contains("already applied")) throw expected;
                        }
                        if (!"probe:tin".equals(((NBTTagCompound) migrated.raw(4).getTagList("TileTicks").tagAt(1)).getString("i")))
                            throw new AssertionError("Unmigrated scheduled tick");
                        probe.missing();
                    }
                    case "read" -> {
                        if (!WorldPreview.open(probe.world.toPath()).chunk(0, 2, 3).isEmpty())
                            throw new AssertionError("Restored block still missing");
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
                section.setExtBlockID(2, 2, 3, 4097);
                throw new AssertionError("Accepted an unregistered block slot");
            } catch (IllegalArgumentException expected) {
                // The previous value must still be intact.
            }
            Highway.generateTerrain(chunk);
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
            if (disk.getInteger("HighwaySectionVersion") != 2 || first.hasKey("Data") || first.hasKey("Add") || first.hasKey("BlockData") || states.getIntArray("data").length != 410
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
            if (section.getExtBlockID(15, 15, 15) != 70000 || section.getExtBlockMetadata(15, 15, 15) != 7
                     || section.isEmpty() || !chunk.getBlockStorageArray()[15].isEmpty()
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
            reject(source, l -> section(l).setByteArray("Data", new byte[2048]), "numeric");
            reject(source, l -> section(l).getByteArray("BlockLight")[0]++, "checksum");
            reject(source, l -> section(l).setInteger("Blocks", section(l).getInteger("Blocks") + 1), "checksum");
            reject(source, l -> section(l).getCompoundTag("block_states").getIntArray("data")[0] |= 7, "index");
            reject(source, l -> section(l).getCompoundTag("block_states").setIntArray("data", new int[1]), "words");
            reject(source, l -> entry(section(l).getCompoundTag("block_states"), 1).setString("Name", "stone"), "stone");
            reject(source, l -> entry(section(l).getCompoundTag("block_states"), 1).setString("Name", "minecraft:air"), "Invalid air");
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

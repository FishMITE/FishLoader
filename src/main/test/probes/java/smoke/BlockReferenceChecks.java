package smoke;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** Runs inside the same isolated processes as HighwaySectionProbe. Only the world tick queue is simulated. */
public final class BlockReferenceChecks {
    private static final List<NextTickListEntry> QUEUE = new ArrayList<>();
    private static final int X = 4;
    private static final int Z = 3;

    private BlockReferenceChecks() {}

    public static List<NextTickListEntry> pending(Chunk chunk) {
        return chunk.xPosition == X ? QUEUE : null;
    }

    public static void scheduled(int x, int y, int z, int slot, int delay, int priority) {
        // The clock in AnvilWorldFixture reads 1.
        var tick = new NextTickListEntry(x, y, z, slot).setScheduledTime(1L + delay);
        tick.setPriority(priority);
        QUEUE.add(tick);
    }

    static void verify(File world, AnvilChunkLoader loader, String mode, Block ore) throws Exception {
        var handler = new AnvilSaveHandler(world.getParentFile(), world.getName(), true);
        var maps = new MapStorage(handler);
        if (mode.equals("write")) {
            // No copper in the section palette: only the scheduled tick references the missing mod.
            scheduled(64, 22, 48, 4095, -2, 1);
            scheduled(65, 128, 49, ore.blockID, 31, -3);
            loader.saveChunk(null, new Chunk(null, X, Z));
            loader.saveExtraData();
            inspectTicks(world);
            saveVillage(maps, village(ore.blockID));
        } else {
            var data = (MapGenStructureData) maps.loadData(MapGenStructureData.class, "Village");
            var tag = data.func_143041_a().getCompoundTag(data.func_143042_b(X, Z));
            var original = tag.copy();
            if (mode.equals("missing")) {
                var provider = new ChunkProviderServer(null, loader, null);
                reject(() -> provider.loadChunk(X, Z), "TileTicks[1]", "probe:copper");
                if (provider.chunkExists(X, Z) || !QUEUE.isEmpty()) throw new AssertionError("Partial tick load");
                reject(() -> MapGenStructureIO.func_143035_a(tag, null), "CA", "probe:copper");
            } else {
                var chunk = loader.loadChunk(null, X, Z);
                if (QUEUE.size() != 2) throw new AssertionError("Wrong number of scheduled ticks");
                checkTick(QUEUE.get(0), 64, 22, 48, 4095, -2, 1);
                checkTick(QUEUE.get(1), 65, 128, 49, ore.blockID, 31, -3);
                var start = MapGenStructureIO.func_143035_a(tag, null);
                checkVillage(start, ore.blockID);
                if (mode.equals("read")) {
                    loader.saveChunk(null, chunk);
                    loader.saveExtraData();
                    inspectTicks(world);
                    saveVillage(maps, start);
                    checkInvalidCrops(tag);
                    QUEUE.get(1).blockID = 4097;
                    rejectSave(loader, chunk);
                }
            }
            if (!tag.equals(original)) throw new AssertionError("Modified source village");
        }
        QUEUE.clear();
        System.out.println("Highway block references " + mode + " verified");
    }

    private static void inspectTicks(File world) throws Exception {
        try (var input = RegionFileCache.getChunkInputStream(world, X, Z)) {
            var list = CompressedStreamTools.read(input).getCompoundTag("Level").getTagList("TileTicks");
            var first = (NBTTagCompound) list.tagAt(0);
            var second = (NBTTagCompound) list.tagAt(1);
            if (list.tagCount() != 2 || !"probe:high".equals(first.getString("i"))
                    || !"probe:copper".equals(second.getString("i"))
                    || second.getInteger("t") != 31 || second.getInteger("p") != -3) {
                throw new AssertionError("Incorrect disk ticks " + list);
            }
        }
    }

    private static void checkTick(NextTickListEntry tick, int x, int y, int z, int id, int delay, int priority) {
        if (tick.blockID != id || tick.xCoord != x || tick.yCoord != y || tick.zCoord != z
                || tick.scheduledTime != delay + 1L || tick.priority != priority) throw new AssertionError(tick);
    }

    private static void rejectSave(AnvilChunkLoader loader, Chunk chunk) throws Exception {
        try {
            loader.saveChunk(null, chunk);
            throw new AssertionError("Bad tick reached the write queue");
        } catch (RegistrySerializationException failure) {
            if (!failure.getMessage().contains("4097") || loader.writeNextIO()) throw failure;
        }
    }

    @FunctionalInterface
    interface InvalidChunk {
        void reject(Consumer<NBTTagCompound> change, String reason) throws Exception;
    }

    static void checkInvalidTicks(InvalidChunk check) throws Exception {
        check.reject(level -> level.setInteger("TileTicks", 1), "TileTicks");
        var ticks = new NBTTagList();
        for (int i = 0; i < 2; i++) {
            var tag = new NBTTagCompound();
            tag.setString("i", "minecraft:stone");
            for (String key : List.of("x", "y", "z", "p", "t")) tag.setInteger(key, i);
            ticks.appendTag(tag);
        }
        var last = (NBTTagCompound) ticks.tagAt(1);
        last.setInteger("i", 1);
        check.reject(level -> level.setTag("TileTicks", ticks), "TileTicks[1]");
        last.removeTag("i");
        check.reject(level -> level.setTag("TileTicks", ticks), "TileTicks[1]");
        last.setString("i", "stone");
        check.reject(level -> level.setTag("TileTicks", ticks), "stone");
        last.setString("i", "minecraft:stone");
        last.setByte("p", (byte) 2);
        check.reject(level -> level.setTag("TileTicks", ticks), "TileTicks[1].p");
        if (!QUEUE.isEmpty()) throw new AssertionError("Scheduled a tick from a rejected list");
    }

    @SuppressWarnings("unchecked")
    private static StructureStart village(int slot) throws Exception {
        var bounds = new StructureBoundingBox(64, 64, 48, 78, 70, 59);
        var random = new Random(196);
        var start = new StructureVillageStart();
        var tag = new NBTTagCompound();
        tag.setTag("BB", bounds.func_143047_a("BB"));
        tag.setTag("Children", new NBTTagList());
        start.func_143020_a(null, tag);
        start.getComponents().add(new ComponentVillageField(null, 7, random, bounds, 2));
        start.getComponents().add(new ComponentVillageField2(null, 7, random, bounds, 2));
        for (Object piece : start.getComponents()) {
            crop(piece, "A").setInt(piece, slot);
            crop(piece, "B").setInt(piece, 4095);
        }
        return start;
    }

    private static Field crop(Object piece, String suffix) throws Exception {
        Field field = piece.getClass().getDeclaredField("cropType" + suffix);
        field.setAccessible(true);
        return field;
    }

    private static void checkVillage(StructureStart start, int slot) throws Exception {
        if (!(start instanceof StructureVillageStart) || start.getComponents().size() != 2) {
            throw new AssertionError("Missing village pieces");
        }
        for (Object piece : start.getComponents()) {
            if (crop(piece, "A").getInt(piece) != slot || crop(piece, "B").getInt(piece) != 4095) {
                throw new AssertionError("Wrong crop slots");
            }
        }
    }

    private static void saveVillage(MapStorage maps, StructureStart start) {
        var tag = start.func_143021_a(X, Z);
        var children = tag.getTagList("Children");
        for (int i = 0; i < 2; i++) {
            var piece = (NBTTagCompound) children.tagAt(i);
            if (!(i == 0 ? "ViDF" : "ViF").equals(piece.getString("id"))
                    || !"probe:copper".equals(piece.getString("CA")) || !"probe:high".equals(piece.getString("CB"))
                    || !(piece.getTag("HPos") instanceof NBTTagInt) || piece.getInteger("GD") != 7
                    || piece.getInteger("O") != 2 || !(piece.getTag("VCount") instanceof NBTTagInt)
                    || (piece.getTag("CC") instanceof NBTTagString) != (i == 0)
                    || (piece.getTag("CD") instanceof NBTTagString) != (i == 0)) throw new AssertionError(piece);
        }
        var data = new MapGenStructureData("Village");
        data.func_143043_a(tag, X, Z);
        data.markDirty();
        maps.setData("Village", data);
        maps.saveAllData();
    }

    private static void checkInvalidCrops(NBTTagCompound tag) {
        var pieces = tag.getTagList("Children");
        for (int i = 0; i < 2; i++) {
            var piece = (NBTTagCompound) pieces.tagAt(i).copy();
            String key = i == 0 ? "CD" : "CB";
            piece.setInteger(key, 1);
            reject(() -> MapGenStructureIO.func_143032_b(piece, null), key);
            piece.removeTag(key);
            reject(() -> MapGenStructureIO.func_143032_b(piece, null), key);
            piece.setString(key, "probe:missing");
            reject(() -> MapGenStructureIO.func_143032_b(piece, null), key, "probe:missing");
        }
    }

    private static void reject(Runnable action, String... reasons) {
        try {
            action.run();
            throw new AssertionError("Malformed block reference accepted");
        } catch (RegistrySerializationException expected) {
            for (String reason : reasons) if (!expected.getMessage().contains(reason)) throw expected;
        }
    }
}

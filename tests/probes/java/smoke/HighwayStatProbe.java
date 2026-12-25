package smoke;

import net.minecraft.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class HighwayStatProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwayStatProbe$Target", args, "server".equals(args[0]));
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
    }

    private static final class Pick extends ItemPickaxe {
        Pick(int id) { super(id - 256, Material.iron); }
    }

    public static final class Target {
        public static void main(String[] args) throws Exception {
            boolean write = args[1].equals("write");
            boolean missing = args[1].equals("missing");
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            if (!write) {
                Highway.registerBlock(Identifier.parse("probe:tin"), Ore::new);
                Registry.register(BuiltInRegistries.ITEM, "probe:tin_pick", new Pick(5000));
                achievement(400, "probe:tin");
            }
            Block ore = missing ? null : Highway.registerBlock(Identifier.parse("probe:copper"), Ore::new);
            Item pick = missing ? null : Registry.register(BuiltInRegistries.ITEM, "probe:pick", new Pick(write ? 5000 : 5001));
            Achievement award = missing ? null : achievement(write ? 400 : 401, "probe:first_pick");
            if (!missing) FurnaceRecipes.smelting().addSmelting(ore.blockID, new ItemStack(pick));
            BuiltInRegistries.freeze();
            var dir = Path.of(args[2]);
            var player = dir.resolve("stats.dat");
            var local = dir.resolve("local.json");
            var world = new AnvilSaveHandler(dir.toFile(), "world", true);
            if (missing) {
                var tag = CompressedStreamTools.decompress(Files.readAllBytes(player));
                rejectRead(tag);
                reject(() -> world.loadWorldInfo());
            } else {
                var mined = StatList.mineBlockStatArray[ore.blockID];
                var used = StatList.objectUseStats[pick.itemID];
                var blockUsed = StatList.objectUseStats[ore.blockID];
                var broken = StatList.objectBreakStats[pick.itemID];
                var crafted = StatList.objectCraftStats[pick.itemID];
                check(ore.blockID > 255 && StatList.itemStats.contains(used) && !StatList.itemStats.contains(blockUsed),
                        "Late statistics");
                Map<Integer, Number> stats = Map.of(
                        mined.statId, 11, used.statId, 12, blockUsed.statId, 13, broken.statId, 14, crafted.statId, 15,
                        StatList.jumpStat.statId, 17, StatList.minutesPlayedStat.statId, 5000000000L,
                        award.statId, (byte) 1, AchievementList.openInventory.statId, (byte) 1);
                var client = Map.of(mined, 11, used, 12, award, 1, StatList.jumpStat, 17);
                checkClientFiles(dir, write, client);
                var tag = new NBTTagCompound();
                StatSerialization.write(tag, stats);
                check(tag.getCompoundTag("minecraft:mined").getInteger("probe:copper") == 11
                        && tag.getCompoundTag("minecraft:broken").getInteger("probe:pick") == 14
                        && tag.getCompoundTag("mite:achievement").getByte("probe:first_pick") == 1
                        && tag.getCompoundTag("mite:achievement").getByte("mite:open_inventory") == 1, "Named statistics");
                if (write) {
                    Files.write(player, CompressedStreamTools.compress(tag));
                    String json = StatFileWriter.func_77441_a("Highway", "local", client);
                    check(json.contains("minecraft:mined|probe:copper"), "Client key");
                    Files.writeString(local, json);
                    var info = new WorldInfo(new WorldSettings(196L, EnumGameType.SURVIVAL, true, false,
                            WorldType.DEFAULT, false), "Highway");
                    info.unlockAchievement(award, "Alex", 19, false);
                    world.saveWorldInfo(info);
                } else {
                    var saved = CompressedStreamTools.decompress(Files.readAllBytes(player));
                    check(saved.equals(tag), "Stats differ after renumbering");
                    var restored = new HashMap<Integer, Number>();
                    StatSerialization.read(saved, restored);
                    check(stats.equals(restored), "Counts or numeric types changed");
                    String json = Files.readString(local);
                    check(client.equals(StatFileWriter.func_77453_b(json)), "Client stats");
                    reject(() -> StatFileWriter.func_77453_b(json.replace("probe:copper", "probe:tin")));
                    reject(() -> StatFileWriter.func_77453_b(json.replace("probe:copper", "probe:gone")));
                    reject(() -> StatFileWriter.func_77453_b("{"));
                    var info = world.loadWorldInfo();
                    var won = info.getWorldAchievement(award);
                    check(won.achievement == award && won.day == 19 && won.username.equals("Alex"), "World achievement");
                    var nbt = won.getAsNBTTagCompound();
                    check(nbt.getString("stat_id").equals("probe:first_pick"), "Achievement key");
                    nbt.setInteger("stat_id", award.statId);
                    reject(() -> new WorldAchievement(nbt));
                    nbt.setString("stat_id", "probe:missing");
                    reject(() -> new WorldAchievement(nbt));
                    saved.getCompoundTag("minecraft:used").setLong("probe:pick", 12);
                    rejectRead(saved);
                    tag.setInteger("1000", 1);
                    rejectRead(tag);
                }
            }
            System.out.println("Highway statistics " + args[1] + " verified");
        }

        private static void checkClientFiles(Path dir, boolean write, Map<StatBase, Integer> client) throws Exception {
            var session = new Session("highway", "local");
            var legacy = dir.resolve("stats_highway.dat");
            var data = dir.resolve("fish-highway/stats/stats_highway_unsent.dat");
            if (write) Files.writeString(legacy, "legacy");
            var writer = new StatFileWriter(session, dir.toFile());
            check(Files.readString(legacy).equals("legacy"), "Moved legacy stats");
            if (write) {
                client.forEach(writer::readStat);
                writer.syncStats();
                check(Files.readString(data).contains("minecraft:mined|probe:copper"), "Local stats file");
            } else {
                check(client.equals(writer.func_77445_b()), "Real client file after renumbering");
                var damaged = Files.readString(data).replace("probe:copper", "probe:gone");
                Files.writeString(data, damaged);
                var failed = new StatFileWriter(session, dir.toFile());
                failed.readStat(StatList.jumpStat, 3);
                failed.syncStats();
                check(Files.readString(data).equals(damaged), "Overwrote unreadable client stats");
            }
        }

        private static Achievement achievement(int id, String name) {
            return new Achievement(id, name, 0, 0, Item.bed, null).registerAchievement();
        }

        private static void rejectRead(NBTTagCompound tag) {
            var stats = new HashMap<Integer, Number>();
            stats.put(StatList.jumpStat.statId, 99);
            var original = tag.copy();
            reject(() -> StatSerialization.read(tag, stats));
            check(stats.equals(Map.of(StatList.jumpStat.statId, 99)) && tag.equals(original), "Partial stat load");
        }

        private static void reject(Runnable action) {
            try {
                action.run();
            } catch (RegistrySerializationException expected) {
                return;
            }
            throw new AssertionError("Invalid statistics accepted");
        }

        private static void check(boolean condition, String what) {
            if (!condition) throw new AssertionError(what);
        }
    }
}

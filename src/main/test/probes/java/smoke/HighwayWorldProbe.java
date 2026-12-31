package smoke;

import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** Exercise both R196 level.dat writers and the primary/backup reader in real save directories. */
public final class HighwayWorldProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwayWorldProbe$Target", args, "server".equals(args[0]));
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
    }

    private static final class Ingot extends Item {
        Ingot() { super("ingot", 1); }
    }

    private static final class TinProjectile extends EntitySnowball {
        TinProjectile(EntityType<TinProjectile> type, World world) { super(world); }
    }
    private static final class TinStorage extends TileEntity {}

    public static final class Target {
        private final Path base;

        private Target(Path base) { this.base = base; }

        public static void main(String[] args) throws Exception {
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            String mode = args[1];
            if (mode.equals("expand")) addTin();
            Block copper = Highway.registerBlock(Identifier.parse("probe:copper"), Ore::new);
            if (mode.equals("reload")) addTin();
            BuiltInRegistries.freeze();
            var probe = new Target(Path.of(args[2]));
            switch (mode) {
                case "write" -> probe.write();
                case "expand" -> probe.expand();
                case "missing" -> probe.missing();
                case "reload" -> probe.reload();
                default -> throw new AssertionError(mode);
            }
            System.out.println("World copper slot " + copper.blockID);
            System.out.println("Highway world " + mode + " verified");
        }

        private static void addTin() {
            var tin = Highway.registerBlock(Identifier.parse("probe:tin"), Ore::new);
            Highway.registerEntityType(Identifier.parse("probe:tin_projectile"), TinProjectile.class,
                    EntityType.Builder.of(TinProjectile::new, MobCategory.MISC));
            Highway.registerBlockEntityType(Identifier.parse("probe:tin_storage"), TinStorage.class,
                    BlockEntityType.Builder.of(TinStorage::new, tin));
            Highway.registerItem(Identifier.parse("probe:ingot"), Ingot::new);
            Highway.registerMaterial(Identifier.parse("probe:tin_material"), new Material("probe.tin").setDurability(12));
            Highway.registerCurse(Identifier.parse("probe:tin_curse"), id -> new Curse(id, "probe.tin_curse"));
        }

        private AnvilSaveHandler handler(String name) {
            return new AnvilSaveHandler(base.toFile(), name, true);
        }

        private static WorldInfo create() {
            return new WorldInfo(new WorldSettings(196L, EnumGameType.SURVIVAL, true, false, WorldType.DEFAULT, false),
                    "Highway");
        }

        private static NBTTagCompound read(Path file) throws Exception {
            try (var input = Files.newInputStream(file)) {
                return CompressedStreamTools.readCompressed(input);
            }
        }

        private static NBTTagCompound format(NBTTagCompound root) {
            return root.getCompoundTag("Data").getCompoundTag("FishHighway");
        }

        private static NBTTagList blocks(NBTTagCompound root) {
            return format(root).getCompoundTag("Registries").getTagList("minecraft:block");
        }

        private NBTTagCompound verify(boolean expanded) throws Exception {
            var root = read(base.resolve("world/level.dat"));
            var data = root.getCompoundTag("Data");
            var format = format(root);
            if (data.getInteger("version") != 19133 || data.getInteger("fml_version") != 1
                    || format.getInteger("DataVersion") != 10 || format.getTags().size() != 3) {
                throw new AssertionError("Wrong storage version");
            }
            var tables = format.getCompoundTag("Registries");
            for (var registry : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM,
                    BuiltInRegistries.ENTITY_TYPE, BuiltInRegistries.BLOCK_ENTITY_TYPE,
                    BuiltInRegistries.MOB_EFFECT, BuiltInRegistries.NATIVE_ENCHANTMENT,
                    BuiltInRegistries.CURSE, BuiltInRegistries.MATERIAL)) {
                String key = registry.key().identifier().toString();
                var list = tables.getTagList(key);
                var names = registry.keySet().stream().map(Identifier::toString).sorted().toList();
                if (list.tagCount() != names.size() || (registry == BuiltInRegistries.BLOCK
                        && names.stream().anyMatch(name -> name.startsWith("probe:tin")) != expanded)) {
                    throw new AssertionError("Incomplete snapshot " + key);
                }
                for (int i = 0; i < list.tagCount(); i++) {
                    if (!(list.tagAt(i) instanceof NBTTagString text) || !text.data.equals(names.get(i))) {
                        throw new AssertionError("Unexpected key in " + key + " at " + i);
                    }
                }
            }
            return root;
        }

        private void write() throws Exception {
            var save = handler("world");
            if (save.loadWorldInfo() != null) throw new AssertionError("Not a fresh directory");
            var info = create();
            info.unlockAchievement(AchievementList.openInventory, "Highway", 7, false);
            save.saveWorldInfo(info);
            verify(false);
            if (new AnvilSaveConverter(base.toFile()).isOldMapFormat("world")) throw new AssertionError("Conversion");
        }

        @SuppressWarnings("unchecked")
        private void expand() throws Exception {
            var save = handler("world");
            var info = save.loadWorldInfo();
            if (info == null || info.getSeed() != 196L) throw new AssertionError("Failed to open after adding tin");
            var tinCurse = BuiltInRegistries.CURSE.getValueOrThrow(Identifier.parse("probe:tin_curse"));
            info.getCurses().add(new Curse("Highway", java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"),
                    tinCurse, 1234L, true, true));
            var player = new NBTTagCompound();
            player.setString("Probe", "preserved");
            save.saveWorldInfoWithPlayer(info, player);
            var root = verify(true);
            var savedCurses = root.getCompoundTag("Data").getTagList("curses");
            if (savedCurses.tagCount() != 1 || !"probe:tin_curse".equals(((NBTTagCompound) savedCurses.tagAt(0)).getString("curse")))
                throw new AssertionError("Expected named curse persistence");
            var old = read(base.resolve("world/level.dat_old"));
            if (blocks(old).tagCount() + 1 != blocks(root).tagCount()) throw new AssertionError("Wrong backup");
        }

        private void missing() throws Exception {
            var preview = org.moddedmite.fishloader.builtin.highway.game.serialization.WorldPreview.open(base.resolve("world"));
            if (preview.missing().stream().noneMatch(group -> group.registry().equals("minecraft:block")
                    && group.namespace().equals("probe") && group.keys().contains("probe:tin")))
                throw new AssertionError("Missing block diagnostics");
            if (preview.missing().stream().noneMatch(group -> group.registry().equals("mite:curse")
                    && group.keys().contains("probe:tin_curse"))
                    || preview.missing().stream().noneMatch(group -> group.registry().equals("mite:material")
                    && group.keys().contains("probe:tin_material")))
                throw new AssertionError("Missing curse or material diagnostics");
            // This process could read the older snapshot. It must not use it to bypass the primary.
            var save = handler("world");
            reject(save::loadWorldInfo, "minecraft:block", "probe:tin", "minecraft:item", "probe:ingot",
                    "minecraft:entity_type", "probe:tin_projectile", "minecraft:block_entity_type", "probe:tin_storage",
                    "mite:curse", "probe:tin_curse", "mite:material", "probe:tin_material");
            reject(() -> save.saveWorldInfo(create()), "probe:tin");
            reject(() -> handler("world").saveWorldInfoWithPlayer(create(), null), "probe:ingot");
            Files.copy(base.resolve("world/level.dat_old"), Files.createDirectories(base.resolve("backup"))
                    .resolve("level.dat_old"));
            if (handler("backup").loadWorldInfo() == null) throw new AssertionError("Backup was not read");
            Files.copy(base.resolve("world/level.dat"), Files.createDirectories(base.resolve("bad-backup"))
                    .resolve("level.dat_old"));
            reject(() -> handler("bad-backup").loadWorldInfo(), "probe:tin");
        }

        private void reload() throws Exception {
            var save = handler("world");
            var info = save.loadWorldInfo();
            if (!"preserved".equals(info.getPlayerNBTTagCompound().getString("Probe"))) {
                throw new AssertionError("Lost player tag");
            }
            var tinCurse = BuiltInRegistries.CURSE.getValueOrThrow(Identifier.parse("probe:tin_curse"));
            if (info.getCurses().size() != 1 || ((Curse) info.getCurses().get(0)).id != tinCurse.id
                    || !((Curse) info.getCurses().get(0)).effect_known) {
                throw new AssertionError("Lost world curse on reload");
            }
            var root = verify(true);
            save.saveWorldInfo(info);
            if (!format(root).equals(format(verify(true)))) throw new AssertionError("Snapshot changed with IDs");
            malformed(root, r -> r.getCompoundTag("Data").setInteger("curses", 1), "world curses");
            malformed(root, r -> ((NBTTagCompound) r.getCompoundTag("Data").getTagList("curses").tagAt(0))
                    .setString("curse", "probe:unknown"), "probe:unknown");
            malformed(root, r -> r.getCompoundTag("Data").setInteger("achievements", 1), "world achievements");
            malformed(root, r -> {
                var list = r.getCompoundTag("Data").getTagList("achievements");
                list.appendTag(list.tagAt(0).copy());
            }, "duplicate world achievement");
            malformed(root, r -> ((NBTTagCompound) r.getCompoundTag("Data").getTagList("achievements").tagAt(0))
                    .setString("stat_id", "probe:unknown"), "probe:unknown");
            malformed(root, r -> r.removeTag("Data"), "Data.FishHighway");
            malformed(root, r -> r.getCompoundTag("Data").setInteger("version", 19132), "Anvil storage version");
            malformed(root, r -> r.getCompoundTag("Data").removeTag("FishHighway"), "Data.FishHighway");
            malformed(root, r -> format(r).setInteger("DataVersion", 1), "DataVersion 1");
            malformed(root, r -> format(r).setInteger("DataVersion", 2), "DataVersion 2");
            malformed(root, r -> format(r).setInteger("DataVersion", 3), "DataVersion 3");
            malformed(root, r -> format(r).setInteger("DataVersion", 4), "DataVersion 4");
            malformed(root, r -> format(r).setInteger("DataVersion", 5), "DataVersion 5");
            malformed(root, r -> format(r).setByte("DataVersion", (byte) 6), "DataVersion");
            malformed(root, r -> format(r).setInteger("DataVersion", 7), "DataVersion 7");
            malformed(root, r -> format(r).getCompoundTag("Registries").removeTag("minecraft:item"), "tables");
            malformed(root, r -> blocks(r).appendTag(blocks(r).tagAt(0).copy()), "duplicate");
            malformed(root, r -> ((NBTTagString) blocks(r).tagAt(0)).data = "stone", "stone");
            malformed(root, r -> blocks(r).removeTag(0), "checksum");
            malformed(root, r -> format(r).removeTag("RegistryChecksum"), "checksum");
            Path damaged = Files.createDirectory(base.resolve("damaged"));
            Files.write(damaged.resolve("level.dat"), new byte[]{1, 2, 3});
            Files.copy(base.resolve("world/level.dat"), damaged.resolve("level.dat_old"));
            reject(() -> handler("damaged").loadWorldInfo(), "Cannot read world metadata");
            Files.createDirectories(base.resolve("orphan/region"));
            reject(() -> handler("orphan").loadWorldInfo(), "Missing level.dat");
            Files.createFile(Files.createDirectory(base.resolve("interrupted")).resolve("level.dat_new"));
            reject(() -> handler("interrupted").loadWorldInfo(), "Interrupted");
            reject(() -> new AnvilSaveConverter(base.toFile()).convertMapFormat("world", null), "conversion");
        }

        private void malformed(NBTTagCompound original, Consumer<NBTTagCompound> change, String expected) throws Exception {
            var root = (NBTTagCompound) original.copy();
            change.accept(root);
            var dir = Files.createTempDirectory(base, "corrupt");
            var file = dir.resolve("level.dat");
            try (var out = Files.newOutputStream(file)) {
                CompressedStreamTools.writeCompressed(root, out);
            }
            Files.copy(base.resolve("world/level.dat"), dir.resolve("level.dat_old"));
            var before = Files.readAllBytes(file);
            var save = handler(dir.getFileName().toString());
            reject(save::loadWorldInfo, expected);
            if (!Arrays.equals(before, Files.readAllBytes(file))) throw new AssertionError("Modified rejected save");
        }

        private static void reject(Runnable action, String... reasons) {
            try {
                action.run();
                throw new AssertionError("Expected " + Arrays.toString(reasons));
            } catch (RegistrySerializationException expected) {
                for (String message : reasons) if (!expected.getMessage().contains(message)) throw expected;
            }
        }
    }
}

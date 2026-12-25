package smoke;

import net.minecraft.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;

public final class HighwayEntityProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwayEntityProbe$Target", args, "server".equals(args[0]));
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
        Ore(int id) { super(id, Material.stone, new BlockConstants()); }
    }

    public static final class Target {
        public static void main(String[] args) throws Exception {
            boolean write = "write".equals(args[1]);
            boolean missing = "missing".equals(args[1]);
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            if (!write) Highway.registerBlock(Identifier.parse("probe:tin"), Ore::new);
            var ore = missing ? null : Highway.registerBlock(Identifier.parse("probe:copper"), Ore::new);
            Registry.register(BuiltInRegistries.BLOCK, "probe:high", new Ore(4095));
            int arrowSlot = write ? 5000 : 5001;
            if (!write) Registry.register(BuiltInRegistries.ITEM, "probe:tin_arrow", new ItemArrow(5000 - 256, Material.iron));
            var item = missing ? null : Registry.register(BuiltInRegistries.ITEM, "probe:arrow",
                    new ItemArrow(arrowSlot - 256, Material.iron));
            BuiltInRegistries.freeze();
            var path = Path.of(args[2]);
            if (write) {
                var root = save(ore.blockID, item);
                Files.write(path, CompressedStreamTools.compress(root));
            } else {
                var root = CompressedStreamTools.decompress(Files.readAllBytes(path));
                var original = root.copy();
                if (missing) missing(root);
                else load(root, ore.blockID, item);
                check(root.equals(original), "Mutated input");
            }
            var wire = path.resolveSibling("entity-packets.bin");
            if (write) Files.write(wire, encodePackets());
            else if (!missing) decodePackets(Files.readAllBytes(wire));
            System.out.println("Highway entities " + args[1] + " verified");
        }

        private static NBTTagCompound save(int slot, ItemArrow item) throws Exception {
            var root = new NBTTagCompound();
            root.setInteger("Writer", slot);
            var falling = new EntityFallingSand(null);
            falling.blockID = slot;
            falling.metadata = 13;
            falling.fallTime = 23;
            falling.fallingBlockTileEntityData = new NBTTagCompound();
            falling.fallingBlockTileEntityData.setInteger("id", 721);
            var tag = write(falling);
            check(!tag.hasKey("TileID") && !tag.hasKey("Tile") && !tag.hasKey("Data"), "Legacy falling IDs");
            named(tag.getCompoundTag("BlockState"), "Name", "probe:copper");
            root.setCompoundTag("Falling", tag);

            var cart = new EntityMinecartEmpty(null);
            check(!write(cart).hasKey("DisplayTile"), "Default cart");
            cart.setDisplayTile(0);
            named(write(cart), "DisplayTile", "minecraft:air");
            cart.setDisplayTile(slot);
            cart.setDisplayTileData(12);
            cart.setDisplayTileOffset(8);
            root.setCompoundTag("Cart", write(cart));
            named(root.getCompoundTag("Cart"), "DisplayTile", "probe:copper");

            var piston = new NBTTagCompound();
            new TileEntityPiston(slot, 11, 3, true, false).writeToNBT(piston);
            named(piston, "blockId", "probe:copper");
            root.setCompoundTag("Piston", piston);

            var enderman = new EntityEnderman(null);
            named(write(enderman), "carried", "minecraft:air");
            enderman.setCarried(slot);
            enderman.setCarryingData(10);
            root.setCompoundTag("Enderman", write(enderman));
            named(root.getCompoundTag("Enderman"), "carried", "probe:copper");

            var arrow = new EntityArrow(null, item, true);
            arrow.setInTile(slot);
            arrow.setInData(9);
            root.setCompoundTag("Arrow", write(arrow));
            named(root.getCompoundTag("Arrow"), "inTile", "probe:copper");
            named(root.getCompoundTag("Arrow"), "arrow_item_id", "probe:arrow");
            for (Entity projectile : projectiles()) {
                var field = projectile instanceof EntityFishHook ? EntityFishHook.class : projectile.getClass().getSuperclass();
                var inTile = field.getDeclaredField("inTile");
                inTile.setAccessible(true);
                inTile.setInt(projectile, 4095);
                var data = write(projectile);
                named(data, "inTile", "probe:high");
                root.setCompoundTag(projectile.getClass().getSimpleName(), data);
            }
            return root;
        }

        private static Entity[] projectiles() {
            return new Entity[]{new EntitySnowball(null), new EntitySmallFireball(null), new EntityFishHook(null)};
        }

        private static void load(NBTTagCompound root, int slot, ItemArrow item) {
            check(slot > 255 && slot != root.getInteger("Writer"), "Expected renumbering");
            var falling = new EntityFallingSand(null);
            falling.readFromNBT(root.getCompoundTag("Falling"));
            check(falling.blockID == slot && falling.metadata == 13 && falling.fallTime == 23
                    && falling.fallingBlockTileEntityData.getInteger("id") == 721, "Falling state");
            var cart = new EntityMinecartEmpty(null);
            cart.readFromNBT(root.getCompoundTag("Cart"));
            check(cart.getDisplayTile().blockID == slot && cart.getDisplayTileData() == 12
                    && cart.getDisplayTileOffset() == 8, "Minecart");
            var piston = (TileEntityPiston) TileEntity.createAndLoadEntity(root.getCompoundTag("Piston"));
            check(piston.getStoredBlockID() == slot && piston.getBlockMetadata() == 11
                    && piston.getPistonOrientation() == 3, "Piston");
            var enderman = new EntityEnderman(null);
            enderman.readFromNBT(root.getCompoundTag("Enderman"));
            check(enderman.getCarried() == slot && enderman.getCarryingData() == 10, "Enderman");
            var arrow = new EntityArrow(null);
            arrow.readFromNBT(root.getCompoundTag("Arrow"));
            check(arrow.getInTile() == slot && arrow.getInData() == 9 && arrow.item_arrow == item, "Arrow");
            for (Entity projectile : projectiles()) {
                projectile.readFromNBT(root.getCompoundTag(projectile.getClass().getSimpleName()));
                named(write(projectile), "inTile", "probe:high");
            }
            var bad = (NBTTagCompound) root.getCompoundTag("Arrow").copy();
            bad.setString("arrow_item_id", "minecraft:bed");
            reject(() -> new EntityArrow(null).readFromNBT(bad), "arrow_item_id");
            bad.setString("arrow_item_id", "probe:arrow");
            bad.setByte("inTile", (byte) 1);
            reject(() -> new EntityArrow(null).readFromNBT(bad), "inTile");
            var air = (NBTTagCompound) root.getCompoundTag("Falling").copy();
            air.getCompoundTag("BlockState").setString("Name", "minecraft:air");
            reject(() -> new EntityFallingSand(null).readFromNBT(air), "BlockState");
            var inconsistent = (NBTTagCompound) root.getCompoundTag("Cart").copy();
            inconsistent.removeTag("CustomDisplayTile");
            reject(() -> new EntityMinecartEmpty(null).readFromNBT(inconsistent), "DisplayTile");
        }

        private static void missing(NBTTagCompound root) {
            reject(() -> new EntityFallingSand(null).readFromNBT(root.getCompoundTag("Falling")), "probe:copper");
            reject(() -> new EntityMinecartEmpty(null).readFromNBT(root.getCompoundTag("Cart")), "probe:copper");
            reject(() -> TileEntity.createAndLoadEntity(root.getCompoundTag("Piston")), "probe:copper");
            reject(() -> new EntityEnderman(null).readFromNBT(root.getCompoundTag("Enderman")), "probe:copper");
            reject(() -> new EntityArrow(null).readFromNBT(root.getCompoundTag("Arrow")), "probe:arrow");
        }

        private static byte[] encodePackets() throws IOException {
            var sender = new EntityEnderman(null);
            sender.setCarried(4095);
            sender.setCarryingData(15);
            var buffer = new ByteArrayOutputStream();
            var out = new DataOutputStream(buffer);
            sender.getDataWatcher().writeWatchableObjects(out);
            var packet = new Packet23VehicleSpawn();
            packet.type = 60;
            packet.throwerEntityId = 1;
            packet.arrow_stuck_in_block = true;
            packet.arrow_in_data = 13;
            for (int slot : new int[]{0, 128, 255, 256, 0xa5c, 4095}) {
                packet.arrow_in_tile = slot;
                packet.writePacketData(out);
                check(packet.arrow_in_tile == slot && packet.arrow_in_data == 13, "Packet mutated");
            }
            out.writeInt(196);
            return buffer.toByteArray();
        }

        private static void decodePackets(byte[] bytes) throws IOException {
            var in = new DataInputStream(new ByteArrayInputStream(bytes));
            var receiver = new EntityEnderman(null);
            receiver.getDataWatcher().updateWatchedObjectsFromList(DataWatcher.readWatchableObjects(in));
            check(receiver.getCarried() == 4095 && receiver.getCarryingData() == 15, "Watcher");
            for (int slot : new int[]{0, 128, 255, 256, 0xa5c, 4095}) {
                var read = new Packet23VehicleSpawn();
                read.readPacketData(in);
                check(read.arrow_in_tile == slot && read.arrow_in_data == 13, "Arrow packet " + slot);
            }
            check(in.readInt() == 196 && in.available() == 0, "Packet framing");
        }

        private static NBTTagCompound write(Entity entity) {
            // The game assigns UUIDs only when constructing entities in a server world.
            if (entity.getUniqueIDSilent() == null) {
                try {
                    var id = Entity.class.getDeclaredField("entityUniqueID");
                    id.setAccessible(true);
                    id.set(entity, java.util.UUID.randomUUID());
                } catch (ReflectiveOperationException failure) {
                    throw new AssertionError(failure);
                }
            }
            var tag = new NBTTagCompound();
            entity.writeToNBT(tag);
            return tag;
        }

        private static void named(NBTTagCompound tag, String key, String name) {
            check(tag.getTag(key) instanceof NBTTagString value && name.equals(value.data), key);
        }

        private static void reject(Runnable operation, String expected) {
            try {
                operation.run();
            } catch (RuntimeException failure) {
                for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                    if (cause instanceof RegistrySerializationException && cause.getMessage().contains(expected)) return;
                }
                throw failure;
            }
            throw new AssertionError("Accepted " + expected);
        }

        private static void check(boolean condition, String message) {
            if (!condition) throw new AssertionError(message);
        }
    }
}

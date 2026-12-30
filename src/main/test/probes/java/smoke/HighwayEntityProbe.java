package smoke;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.world.item.component.UseRemainder;

import net.minecraft.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.entity.BlockEntityType;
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

    private static final class Bolt extends EntitySnowball {
        Bolt(EntityType<Bolt> type, World world) { super(world); }
    }

    private static final class Other extends EntitySnowball {
        Other(EntityType<Other> type, World world) { super(world); }
    }

    private static final class Storage extends TileEntity {}

    public static final class Target {
        private static EntityType<Bolt> bolt;
        private static BlockEntityType<Storage> storage;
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
            if (!write) Highway.registerEntityType(Identifier.parse("probe:other"), Other.class,
                    EntityType.Builder.of(Other::new, MobCategory.MISC));
            if (!missing) {
                bolt = Highway.registerEntityType(Identifier.parse("probe:bolt"), Bolt.class,
                        EntityType.Builder.of(Bolt::new, MobCategory.MISC).clientTrackingRange(4).updateInterval(7));
                storage = Highway.registerBlockEntityType(Identifier.parse("probe:storage"), Storage.class,
                        BlockEntityType.Builder.of(Storage::new, ore));
            }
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
            var savedBolt = bolt.create(null);
            var tracker = new EntityTracker(null);
            tracker.addEntityToTracker(savedBolt);
            var tracked = EntityTracker.class.getDeclaredField("trackedEntities");
            tracked.setAccessible(true);
            var entry = (EntityTrackerEntry) ((java.util.Set<?>) tracked.get(tracker)).iterator().next();
            check(entry.blocksDistanceThreshold == 64 && entry.updateFrequency == 7, "Tracking parameters");
            write(savedBolt);
            var mount = new EntityMinecartEmpty(null);
            write(mount);
            savedBolt.ridingEntity = mount;
            var envelope = new NBTTagCompound();
            check(savedBolt.writeToNBTOptional(envelope), "Skipped projectile");
            named(envelope, "id", "probe:bolt");
            named(envelope.getCompoundTag("Riding"), "id", "minecraft:minecart");
            root.setCompoundTag("Bolt", envelope);
            root.setInteger("BoltWriter", EntityList.getEntityID(savedBolt));
            saveSpawnReferences(root, EntityList.getEntityID(savedBolt));
            var box = new NBTTagCompound();
            var tile = storage.create();
            tile.setCustomInvName("Probe");
            tile.writeToNBT(box);
            named(box, "id", "probe:storage");
            named(box, "CustomName", "Probe");
            root.setCompoundTag("Storage", box);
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
            named(piston, "id", "minecraft:piston");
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

        private static void saveSpawnReferences(NBTTagCompound root, int id) {
            var source = new ItemStack(Item.monsterPlacer, 2, id);
            ((MutableDataComponentHolder)(Object)source).set(DataComponents.USE_REMAINDER, new UseRemainder(source));
            var egg = source.writeToNBT(new NBTTagCompound());
            named(egg, "subtype", "probe:bolt");
            root.setCompoundTag("Egg", egg);

            var spawner = new TileEntityMobSpawner();
            var logic = spawner.getSpawnerLogic();
            var properties = new NBTTagCompound("SpawnData");
            var riding = new NBTTagCompound();
            riding.setString("id", "MinecartChest");
            var nested = new NBTTagCompound();
            nested.setString("id", "probe:bolt");
            riding.setCompoundTag("Riding", nested);
            properties.setCompoundTag("Riding", riding);
            var custom = new NBTTagCompound();
            custom.setInteger("id", 721);
            properties.setCompoundTag("Custom", custom);
            logic.setRandomMinecart(new WeightedRandomMinecart(logic, properties, "Zombie"));
            var tag = new NBTTagCompound();
            spawner.writeToNBT(tag);
            named(tag, "EntityId", "minecraft:zombie");
            named(tag.getCompoundTag("SpawnData").getCompoundTag("Riding"), "id", "minecraft:chest_minecart");
            var entry = (NBTTagCompound) tag.getTagList("SpawnPotentials").tagAt(0);
            named(entry, "Type", "minecraft:zombie");
            named(entry.getCompoundTag("Properties").getCompoundTag("Riding"), "id", "minecraft:chest_minecart");
            check("SpawnData".equals(properties.getName()), "Renamed live properties");
            named(riding, "id", "MinecartChest");
            entry.setInteger("Weight", 13);
            entry.setString("Type", "probe:bolt");
            root.setCompoundTag("Spawner", tag);

            var cart = new EntityMinecartMobSpawner(null);
            cart.func_98039_d().setMobID("minecraft:pig");
            check("Pig".equals(cart.func_98039_d().getEntityNameToSpawn()), "Canonical mob ID");
            var data = write(cart);
            named(data, "EntityId", "minecraft:pig");
            root.setCompoundTag("SpawnerCart", data);
        }

        private static void loadSpawnReferences(NBTTagCompound root, int id) {
            var egg = ItemStack.loadItemStackFromNBT(root.getCompoundTag("Egg"));
            check(egg.getItemSubtype() == id && egg.stackSize == 2, "Renumbered egg");
            check(((MutableDataComponentHolder)(Object)egg).get(DataComponents.USE_REMAINDER).create().getItemSubtype() == id,
                    "Renumbered remainder egg");
            var bad = (NBTTagCompound) root.getCompoundTag("Egg").copy();
            bad.setShort("subtype", (short) 54);
            reject(() -> ItemStack.loadItemStackFromNBT(bad), "subtype");
            bad.removeTag("subtype");
            reject(() -> ItemStack.loadItemStackFromNBT(bad), "subtype");

            var saved = root.getCompoundTag("Spawner");
            var spawner = (TileEntityMobSpawner) TileEntity.createAndLoadEntity(saved);
            var logic = spawner.getSpawnerLogic();
            check("Zombie".equals(logic.getEntityNameToSpawn()), "Spawner runtime name");
            var data = logic.getRandomMinecart().field_98222_b;
            named(data.getCompoundTag("Riding"), "id", "MinecartChest");
            check(data.getCompoundTag("Custom").getInteger("id") == 721, "Custom tag");
            var again = new NBTTagCompound(saved.getName());
            spawner.writeToNBT(again);
            check(saved.equals(again), "Changed spawner weights or names");
            var broken = (NBTTagCompound) saved.copy();
            ((NBTTagCompound) broken.getTagList("SpawnPotentials").tagAt(0)).setString("Type", "probe:absent");
            reject(() -> TileEntity.createAndLoadEntity(broken), "probe:absent");
            var cart = new EntityMinecartMobSpawner(null);
            cart.readFromNBT(root.getCompoundTag("SpawnerCart"));
            check("Pig".equals(cart.func_98039_d().getEntityNameToSpawn()), "Spawner cart type");
        }

        private static Entity[] projectiles() {
            return new Entity[]{new EntitySnowball(null), new EntitySmallFireball(null), new EntityFishHook(null)};
        }

        private static void load(NBTTagCompound root, int slot, ItemArrow item) {
            var envelope = root.getCompoundTag("Bolt");
            var savedBolt = EntityList.createEntityFromNBT(envelope, null);
            loadSpawnReferences(root, EntityList.getEntityID(savedBolt));
            check(savedBolt.getType() == bolt && EntityList.getEntityID(savedBolt) != root.getInteger("BoltWriter"),
                    "Changed projectile ID");
            check(EntityList.createEntityFromNBT(envelope.getCompoundTag("Riding"), null) instanceof EntityMinecartEmpty,
                    "Mount type");
            check(TileEntity.createAndLoadEntity(root.getCompoundTag("Storage")).getType() == storage, "Storage type");
            var invalid = new NBTTagCompound();
            invalid.setString("id", "Zombie");
            reject(() -> EntityList.createEntityFromNBT(invalid, null), "Zombie");
            invalid.setInteger("id", 54);
            reject(() -> EntityList.createEntityFromNBT(invalid, null), "id");
            reject(() -> TileEntity.createAndLoadEntity(invalid), "id");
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
            reject(() -> ItemStack.loadItemStackFromNBT(root.getCompoundTag("Egg")), "probe:bolt");
            reject(() -> TileEntity.createAndLoadEntity(root.getCompoundTag("Spawner")), "probe:bolt");
            reject(() -> EntityList.createEntityFromNBT(root.getCompoundTag("Bolt"), null), "probe:bolt");
            reject(() -> TileEntity.createAndLoadEntity(root.getCompoundTag("Storage")), "probe:storage");
            reject(() -> new EntityFallingSand(null).readFromNBT(root.getCompoundTag("Falling")), "probe:copper");
            reject(() -> new EntityMinecartEmpty(null).readFromNBT(root.getCompoundTag("Cart")), "probe:copper");
            reject(() -> TileEntity.createAndLoadEntity(root.getCompoundTag("Piston")), "probe:copper");
            reject(() -> new EntityEnderman(null).readFromNBT(root.getCompoundTag("Enderman")), "probe:copper");
            reject(() -> new EntityArrow(null).readFromNBT(root.getCompoundTag("Arrow")), "probe:arrow");
        }

        private static byte[] encodePackets() throws IOException {
            var sender = new EntityEnderman(null);
            sender.setCarried(70000);
            sender.setCarryingData(15);
            var buffer = new ByteArrayOutputStream();
            var out = new DataOutputStream(buffer);
            sender.getDataWatcher().writeWatchableObjects(out);
            var packet = new Packet23VehicleSpawn();
            packet.type = 60;
            packet.throwerEntityId = 1;
            packet.arrow_stuck_in_block = true;
            packet.arrow_in_data = 13;
            for (int slot : new int[]{0, 128, 255, 256, 0xa5c, 4095, 4096, 65535, 70000}) {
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
            check(receiver.getCarried() == 70000 && receiver.getCarryingData() == 15, "Watcher");
            for (int slot : new int[]{0, 128, 255, 256, 0xa5c, 4095, 4096, 65535, 70000}) {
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

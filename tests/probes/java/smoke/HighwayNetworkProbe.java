package smoke;

import net.minecraft.*;
import net.minecraft.core.Registry;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.state.BlockState;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryLayout;

import org.moddedmite.fishloader.builtin.highway.game.network.EntitySpawn;

import net.minecraft.world.entity.SpawnData;
import java.nio.ByteBuffer;
import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class HighwayNetworkProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwayNetworkProbe$Target", args, "server".equals(args[0]));
    }

    private static final class Ore extends Block {
        Ore() { super(Material.stone, new BlockConstants()); }
        Ore(int slot) { super(slot, Material.stone, new BlockConstants()); }
    }

    private static final class Pick extends ItemPickaxe {
        Pick(int slot) { super(slot - 256, Material.iron); }
    }

    private static class BaseBolt extends EntitySnowball {
        static final EntityDataAccessor<Boolean> ACTIVE = SynchedEntityData.defineId(BaseBolt.class, EntityDataSerializers.BOOLEAN);
        BaseBolt(World world) { super(world); }
        @Override protected void entityInit() {
            super.entityInit();
            getDataWatcher().addObject(2, "legacy");
        }
        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(ACTIVE, false);
        }
    }

    private static final class Bolt extends BaseBolt implements SpawnData {
        static final EntityDataAccessor<ItemStack> STACK = SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.ITEM_STACK);
        static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.OPTIONAL_UUID);
        static final EntityDataAccessor<Integer> POWER = SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.INT);
        static final EntityDataAccessor<BlockState> STATE = SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.BLOCK_STATE);
        static final EntityDataAccessor<Identifier> SKIN = SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.IDENTIFIER);
        static final EntityDataAccessor<Short> RAW = SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.SHORT);
        static final EntityDataAccessor<Integer> EXTRA = Boolean.getBoolean("probe.extraField")
                ? SynchedEntityData.defineId(Bolt.class, EntityDataSerializers.INT) : null;
        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(POWER, 0).define(STACK, null).define(OWNER, Optional.empty());
            builder.define(STATE, BlockState.AIR).define(SKIN, Identifier.parse("probe:default")).define(RAW, (short) 0);
            if (EXTRA != null) builder.define(EXTRA, 0);
        }
        int charge;
        @Override public void writeSpawnData(ByteBuffer buffer) { buffer.putInt(charge); }
        @Override public void readSpawnData(ByteBuffer buffer) {
            if (!buffer.isReadOnly() || getThrower() == null) throw new AssertionError("Missing owner");
            charge = buffer.getInt();
        }
        Bolt(EntityType<Bolt> type, World world) { super(world); }
    }

    private static final class Scout extends EntityEnderman {
        Scout(EntityType<Scout> type, World world) { super(world); }
    }

    private static final class Guard extends EntityEnderman {
        Guard(EntityType<Guard> type, World world) { super(world); }
    }

    public static final class Target {
        private static void registerGuard() {
            Highway.registerEntityType(Identifier.parse("probe:guard"), Guard.class,
                    EntityType.Builder.of(Guard::new, MobCategory.MONSTER));
        }

        public static void main(String[] args) throws Exception {
            boolean server = args[0].equals("server");
            if (server) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();
            StatList.nopInit();
            var first = Highway.registerBlock(Identifier.parse(server ? "probe:copper" : "probe:tin"), Ore::new);
            var second = Highway.registerBlock(Identifier.parse(server ? "probe:tin" : "probe:copper"), Ore::new);
            var ore = server ? first : second;
            var hiddenName = Identifier.parse("probe:hidden");
            var other = Identifier.parse("probe:other_hidden");
            var a = Highway.registerBlockOnly(server ? hiddenName : other, Ore::new);
            var b = Highway.registerBlockOnly(server ? other : hiddenName, Ore::new);
            var hidden = server ? a : b;
            check(BuiltInRegistries.ITEM.getValue(hiddenName) == null && Item.itemsList[hidden.blockID] == null
                    && !hidden.canBeCarried() && !hidden.canSilkHarvest(0) && hidden.getItemStacks().isEmpty()
                    && hidden.idPicked(null, 0, 0, 0) == 0 && hidden.dropBlockAsItself(null) == 0, "Block only");
            Registry.register(BuiltInRegistries.BLOCK, "probe:high", new Ore(server ? 4095 : 1024));
            var pick = Registry.register(BuiltInRegistries.ITEM, "probe:pick", new Pick(server ? 5000 : 5001));
            Registry.register(BuiltInRegistries.ITEM, "probe:arrow", new ItemArrow((server ? 5001 : 5000) - 256, Material.iron));
            var award = new Achievement(server ? 400 : 401, "probe:network", 0, 0, pick, null).registerAchievement();
            if (!server) registerGuard();
            var scout = Highway.registerEntityType(Identifier.parse("probe:scout"), Scout.class,
                    EntityType.Builder.of(Scout::new, MobCategory.MONSTER));
            var bolt = Highway.registerEntityType(Identifier.parse("probe:bolt"), Bolt.class,
                    EntityType.Builder.of(Bolt::new, MobCategory.MISC));
            if (server) registerGuard();
            int scoutId = BuiltInRegistries.ENTITY_TYPE.getId(scout);
            BuiltInRegistries.freeze();
            var dir = Path.of(args[1]);
            var hello = RegistryHandshake.of(Packet.class);
            var wire = dir.resolve("play.bin");
            if (server) {
                Files.writeString(dir.resolve("hello"), hello.signature());
                try (var out = new DataOutputStream(Files.newOutputStream(wire))) {
                    out.writeInt(ore.blockID);
                    out.writeInt(scoutId);
                    var awards = new HashMap<Achievement, WorldAchievement>();
                    awards.put(award, new WorldAchievement(award, "Alex", 9));
                    Packet.writePacket(new Packet1Login(7, WorldType.DEFAULT, EnumGameType.SURVIVAL, false, 0,
                            1, 128, 8, (byte) 0, awards, 196, 196, false, 1L, 2L), out);
                    Packet.writePacket(new Packet103SetSlot(1, 2, new ItemStack(pick)), out);
                    Packet.writePacket(new Packet103SetSlot(1, 3, new ItemStack(ore)), out);
                    Packet.writePacket(new Packet103SetSlot(1, 4, null), out);
                    var mob = new Packet24MobSpawn(scout.create(null));
                    mob.entity_id = 78901;
                    Packet.writePacket(mob, out);
                    var shot = bolt.create(null);
                    shot.entityId = 78902;
                    shot.charge = 123456;
                    var owner = scout.create(null);
                    owner.entityId = 78901;
                    var field = EntityThrowable.class.getDeclaredField("thrower");
                    field.setAccessible(true);
                    field.set(shot, owner);
                    shot.setPositionAndRotation(-3.25, 65, 4.5, 45, -45);
                    shot.setVelocity(0.5, -0.25, 1);
                    var entry = new EntityTrackerEntry(shot, 80, 3, true);
                    var spawn = EntityTrackerEntry.class.getDeclaredMethod("getPacketForThisEntity");
                    spawn.setAccessible(true);
                    var packet = (Packet) spawn.invoke(entry);
                    shot.charge = 0;
                    int start = out.size();
                    Packet.writePacket(packet, out);
                    check(out.size() - start == packet.getPacketSize() + 1, "Spawn packet size");
                    var data = shot.getEntityData();
                    var stack = new ItemStack(pick);
                    data.set(Bolt.STACK, stack);
                    stack.stackSize = 8;
                    data.get(Bolt.STACK).stackSize = 9;
                    data.set(Bolt.OWNER, Optional.of(new UUID(4L, 5L)));
                    data.set(Bolt.STATE, BlockState.of(BuiltInRegistries.BLOCK.byId(4095), 15));
                    data.set(Bolt.RAW, (short) -1);
                    data.set(Bolt.SKIN, Identifier.parse("probe:skins/bolt"));
                    data.set(Bolt.ACTIVE, true);
                    data.set(Bolt.POWER, 77);
                    Packet.writePacket(new Packet40EntityMetadata(shot.entityId, shot.getDataWatcher(), true), out);
                    shot.getDataWatcher().unwatchAndReturnAllWatched();
                    data.set(Bolt.POWER, 77);
                    data.set(Bolt.STACK, new ItemStack(pick));
                    check(!data.isDirty(), "Unchanged metadata");
                    data.set(Bolt.POWER, 123);
                    check(data.isDirty(), "Dirty metadata");
                    Packet.writePacket(new Packet40EntityMetadata(shot.entityId, shot.getDataWatcher(), false), out);
                    data.set(Bolt.STATE, BlockState.AIR);
                    data.set(Bolt.STACK, null);
                    data.set(Bolt.OWNER, Optional.empty());
                    Packet.writePacket(new Packet40EntityMetadata(shot.entityId, shot.getDataWatcher(), false), out);
                    Packet.writePacket(new Packet103SetSlot(1, 5, new ItemStack(Item.monsterPlacer, 2, scoutId)), out);
                    Packet.writePacket(new Packet103SetSlot(1, 6, new ItemStack(Block.cloth, 1, 5)), out);
                    var spawner = new TileEntityMobSpawner();
                    spawner.getSpawnerLogic().setMobID("probe:scout");
                    Packet.writePacket(spawner.getDescriptionPacket(), out);
                    var change = new Packet53BlockChange();
                    change.type = hidden.blockID;
                    change.metadata = 11;
                    Packet.writePacket(change, out);
                    var arrow = new Packet23VehicleSpawn();
                    arrow.type = 60;
                    arrow.throwerEntityId = 1;
                    arrow.arrow_item_id = 5001;
                    arrow.arrow_in_tile = ore.blockID;
                    arrow.arrow_in_data = 12;
                    Packet.writePacket(arrow, out);
                    Packet.writePacket(new Packet91PlayerStat(StatList.mineBlockStatArray[ore.blockID], 37), out);
                    Packet.writePacket(new Packet93WorldAchievement(award, "Alex", 9), out);
                    out.writeInt(196);
                }
            } else {
                var sig = Files.readString(dir.resolve("hello"));
                if (Boolean.getBoolean("probe.extraField")) {
                    check(!hello.accepts(List.of(sig)), "Incompatible entity layout accepted");
                    System.out.println("Highway rejected incompatible entity layout");
                    return;
                }
                check(sig.startsWith("fish-highway/4/") && !hello.accepts(List.of(sig.replace("/4/", "/3/"))),
                        "Protocol version");
                check(hello.accepts(List.of("FishModLoader", sig)) && !hello.accepts(List.of(sig, sig))
                        && !hello.accepts(List.of("FishModLoader")) && !hello.accepts(List.of(sig + "0")), "Handshake");
                var connection = new RegistryConnection();
                try (var socket = new Socket(); var in = new DataInputStream(Files.newInputStream(wire))) {
                    int remote = in.readInt();
                    int remoteScout = in.readInt();
                    check(remoteScout != scoutId && EntityList.getClassFromID(remoteScout) == Guard.class,
                            "Entity IDs must be swapped");
                    check(remote == first.blockID && remote != ore.blockID, "Expected swapped slots");
                    var login = (Packet1Login) connection.read(null, in, socket);
                    check(login.achievements.containsKey(award), "Login achievement");
                    var stack = (Packet103SetSlot) connection.read(null, in, socket);
                    check(stack.myItemStack.getItem() == pick, "Damageable item");
                    var form = (Packet103SetSlot) connection.read(null, in, socket);
                    check(form.myItemStack.itemID == ore.blockID, "Block item");
                    check(((Packet103SetSlot) connection.read(null, in, socket)).myItemStack == null, "Empty slot");
                    var mob = (Packet24MobSpawn) connection.read(null, in, socket);
                    check(mob.type == scoutId && mob.entity_id == 78901
                            && EntityList.createEntityByID(mob.type, null).getType() == scout, "Mob spawn type");
                    var custom = (Packet23VehicleSpawn) connection.read(null, in, socket);
                    var owner = scout.create(null);
                    owner.entityId = mob.entity_id;
                    var shot = (Bolt) EntitySpawn.create(custom, null, id -> id == owner.entityId ? owner : null);
                    check(shot.getThrower() == owner && shot.charge == 123456, "Spawn data snapshot");
                    check(shot.getType() == bolt && shot.entityId == 78902 && Math.abs(shot.posX + 3.25) <= 1.0 / 4095
                            && shot.posY == SpatialScaler.getPosY(SpatialScaler.getScaledPosY(65.0))
                            && Math.abs(shot.posZ - 4.5) <= 1.0 / 4095 && shot.motionX == 0.5
                            && shot.motionY == -0.25 && shot.motionZ == 1 && shot.rotationYaw == 45
                            && shot.rotationPitch == -45, "Custom projectile spawn");
                    var data = shot.getEntityData();
                    check(!data.get(Bolt.ACTIVE) && data.get(Bolt.POWER) == 0, "Metadata defaults");
                    check(data.get(Bolt.STATE).isAir(), "Initial air");
                    var full = (Packet40EntityMetadata) connection.read(null, in, socket);
                    applyMetadata(connection, shot, full);
                    check(data.get(Bolt.STATE).getBlock().blockID == 1024 && data.get(Bolt.STATE).getMetadata() == 15
                            && data.get(Bolt.STATE).identifier().equals(Identifier.parse("probe:high"))
                            && data.get(Bolt.RAW) == -1 && data.get(Bolt.SKIN).equals(Identifier.parse("probe:skins/bolt")),
                            "Mapped block state and identifier");
                    check(full.entityId == shot.entityId && data.get(Bolt.ACTIVE) && data.get(Bolt.POWER) == 77
                            && "legacy".equals(shot.getDataWatcher().getWatchableObjectString(2)), "Inherited metadata");
                    check(data.get(Bolt.STACK).itemID == pick.itemID && data.get(Bolt.STACK).stackSize == 1
                            && data.get(Bolt.OWNER).equals(Optional.of(new UUID(4L, 5L))), "Stack and UUID metadata");
                    var delta = (Packet40EntityMetadata) connection.read(null, in, socket);
                    applyMetadata(connection, shot, delta);
                    check(delta.getMetadata().size() == 1 && data.get(Bolt.POWER) == 123, "Metadata delta");
                    var clear = (Packet40EntityMetadata) connection.read(null, in, socket);
                    applyMetadata(connection, shot, clear);
                    check(clear.getMetadata().size() == 3 && data.get(Bolt.STATE).isAir() && data.get(Bolt.STACK) == null
                            && data.get(Bolt.OWNER).isEmpty(), "Cleared metadata");
                    var encoded = new ByteArrayOutputStream();
                    custom.writePacketData(new DataOutputStream(encoded));
                    byte[] raw = encoded.toByteArray();
                    rejectSpawn(java.util.Arrays.copyOf(raw, raw.length - 1), EOFException.class);
                    // The four-byte charge follows the unsigned length.
                    ByteBuffer.wrap(raw).putShort(raw.length - 6, (short) (SpawnData.MAX_BYTES + 1));
                    rejectSpawn(raw, IOException.class);
                    custom.throwerEntityId = scoutId;
                    try {
                        EntitySpawn.create(custom, null);
                        throw new AssertionError("Mob accepted as projectile");
                    } catch (IllegalArgumentException expected) {
                        check(expected.getMessage().contains("spawn type"), "Unexpected rejection");
                    }
                    var egg = ((Packet103SetSlot) connection.read(null, in, socket)).myItemStack;
                    check(egg.getItemSubtype() == scoutId && egg.stackSize == 2, "Incoming spawn egg");
                    check(replySubtype(connection, egg) == remoteScout && egg.getItemSubtype() == scoutId
                            && replySubtype(new RegistryConnection(), egg) == scoutId, "Outgoing egg isolation");
                    var cloth = ((Packet103SetSlot) connection.read(null, in, socket)).myItemStack;
                    check(cloth.getItemSubtype() == 5 && replySubtype(connection, cloth) == 5, "Ordinary subtype");
                    var tile = (Packet132TileEntityData) connection.read(null, in, socket);
                    check(tile.actionType == 1 && "probe:scout".equals(tile.data.getString("EntityId"))
                            && TileEntity.createAndLoadEntity(tile.data) instanceof TileEntityMobSpawner,
                            "Spawner update");
                    var change = (Packet53BlockChange) connection.read(null, in, socket);
                    check(change.type == hidden.blockID && change.metadata == 11, "Block-only change");
                    var arrow = (Packet23VehicleSpawn) connection.read(null, in, socket);
                    check(arrow.arrow_item_id == 5000 && arrow.arrow_in_tile == ore.blockID && arrow.arrow_in_data == 12,
                            "Arrow spawn");
                    var stat = (Packet91PlayerStat) connection.read(null, in, socket);
                    var bytes = new ByteArrayOutputStream();
                    stat.writePacketData(new DataOutputStream(bytes));
                    var statData = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
                    check(statData.readInt() == StatList.mineBlockStatArray[ore.blockID].statId && statData.readInt() == 37,
                            "Mined statistic");
                    var won = (Packet93WorldAchievement) connection.read(null, in, socket);
                    check(won.achievement == award && won.day == 9 && in.readInt() == 196 && in.read() == -1, "Packet framing");
                    connection.process(new Packet53BlockChange() {
                        @Override public void processPacket(NetHandler unused) {
                            var ids = RegistryConnection.ids();
                            var section = new ExtendedBlockStorage(0, true);
                            section.setExtBlockID(0, 0, 0, remote);
                            section.setExtBlockID(1, 0, 0, 4095);
                            ids.section(section);
                            check(section.getExtBlockID(0, 0, 0) == ore.blockID
                                    && section.getExtBlockID(1, 0, 0) == 1024, "Chunk nibbles");
                            byte[] data = {2, 3, 4, (byte) (remote >>> 8), (byte) remote, 13};
                            int[] received = new int[2];
                            ids.changes(data, 1, 0, 0, (x, y, z, id, meta) -> {
                                received[0] = id;
                                received[1] = meta;
                            });
                            check(received[0] == ore.blockID && received[1] == 13 && data[4] == (byte) remote, "Packet97");
                        }
                    }, null);
                    check(RegistryConnection.ids().block(remote) == remote, "Leaked packet scope");
                    check(reply(connection, stack.myItemStack) == 5000 && stack.myItemStack.itemID == 5001,
                            "Outgoing item");
                    check(reply(new RegistryConnection(), stack.myItemStack) == 5001, "Leaked connection");
                }
                var layout = new ByteArrayOutputStream();
                RegistryLayout.local().write(new DataOutputStream(layout));
                byte[] bad = layout.toByteArray();
                check(bad.length == RegistryLayout.local().size(), "Layout size");
                int last = bad.length - 2;
                var duplicate = bad.clone();
                duplicate[last] = bad[last - 2];
                duplicate[last + 1] = bad[last - 1];
                reject(duplicate);
                var invalid = bad.clone();
                invalid[last] = invalid[last + 1] = 0;
                reject(invalid);
                invalid[last] = (byte) 128;
                reject(invalid);
                bad[4] ^= 1;
                reject(bad);
                bad[4] ^= 1;
                bad[36] = bad[37] = 0;
                reject(bad);
            }
            System.out.println("Highway network " + args[0] + " verified");
        }

        private static int replySubtype(RegistryConnection connection, ItemStack stack) throws IOException {
            var bytes = new ByteArrayOutputStream();
            connection.write(new Packet107CreativeSetSlot(3, stack), new DataOutputStream(bytes));
            var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
            check(in.readUnsignedByte() == 107 && in.readShort() == 3, "Outgoing packet");
            return Packet.readItemStack(in).getItemSubtype();
        }

        private static int reply(RegistryConnection connection, ItemStack stack) throws IOException {
            var bytes = new ByteArrayOutputStream();
            connection.write(new Packet107CreativeSetSlot(3, stack), new DataOutputStream(bytes));
            var in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
            check(in.readUnsignedByte() == 107 && in.readShort() == 3, "Outgoing packet");
            return in.readShort();
        }

        private static void rejectSpawn(byte[] raw, Class<? extends IOException> expected) throws IOException {
            try {
                new Packet23VehicleSpawn().readPacketData(new DataInputStream(new ByteArrayInputStream(raw)));
                throw new AssertionError("Accepted malformed spawn data");
            } catch (IOException failure) {
                if (failure.getClass() != expected) throw failure;
            }
        }

        private static void reject(byte[] data) {
            try {
                RegistryLayout.local().read(new DataInputStream(new ByteArrayInputStream(data)));
            } catch (IOException expected) {
                return;
            }
            throw new AssertionError("Invalid login accepted");
        }

        private static void applyMetadata(RegistryConnection connection, Entity entity, Packet40EntityMetadata packet) {
            connection.process(new Packet40EntityMetadata() {
                @Override public void processPacket(NetHandler ignored) {
                    var values = RegistryConnection.ids().metadata(entity, packet.getMetadata());
                    entity.getDataWatcher().updateWatchedObjectsFromList(values);
                }
            }, null);
        }

        private static void check(boolean ok, String message) {
            if (!ok) throw new AssertionError(message);
        }
    }
}

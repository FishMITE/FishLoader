package smoke;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.world.item.component.UseRemainder;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import net.minecraft.world.level.block.state.properties.*;
import org.moddedmite.fishloader.builtin.highway.game.block.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.codec.ByteBufCodecs;
import org.moddedmite.fishloader.builtin.highway.game.network.ComponentNetwork;
import org.moddedmite.fishloader.builtin.highway.api.LegacyBindings;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import net.minecraft.world.level.block.state.BlockState;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;
import org.moddedmite.fishloader.builtin.highway.game.network.MapItemSlot;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.moddedmite.fishloader.builtin.highway.game.network.ChunkPalettes;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryLayout;

import org.moddedmite.fishloader.builtin.highway.game.network.EntitySpawn;

import org.moddedmite.fishloader.builtin.highway.api.network.SpawnData;
import java.nio.ByteBuffer;
import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
        private final DataComponentMap defaults;

        Pick(int slot, DataComponentType<String> owner) {
            super(slot - 256, Material.iron);
            defaults = DataComponentMap.builder().set(owner, Boolean.getBoolean("probe.otherDefaults") ? "B" : "A").build();
        }

        // Item constructs preview stacks during super(), before Pick can assign its defaults.
        @Override public DataComponentMap getComponents() { return defaults == null ? DataComponentMap.EMPTY : defaults; }
    }

    private static final class ProbeMap extends ItemMap {
        ProbeMap() { super(ConstructionContext.takeItemId(), "probe"); }
    }

    private static final class ExtraItem extends Item {
        ExtraItem() { super("probe", 1); }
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
        private final Entity[] parts = {new EntitySnowball(null),new EntitySnowball(null)};
        @Override public Entity[] getParts() { return parts; }
        MobCategory category = MobCategory.MISC;
        public MobCategory getClassification(boolean spawning) { return spawning ? category : MobCategory.MISC; }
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

    private static final class DummyMob extends EntityEnderman {
        DummyMob(EntityType<DummyMob> type, World world) { super(world); }
    }

    private static final class Warden extends EntityEnderman
            implements net.neoforged.neoforge.entity.IEntityWithComplexSpawn {
        int badge;
        String label = "";

        Warden(EntityType<Warden> type, World world) { super(world); }

        @Override
        public void writeSpawnData(net.minecraft.network.RegistryFriendlyByteBuf buffer) throws IOException {
            buffer.writeVarInt(badge);
            buffer.writeUtf(label);
        }

        @Override
        public void readSpawnData(net.minecraft.network.RegistryFriendlyByteBuf buffer) throws IOException {
            badge = buffer.readVarInt();
            label = buffer.readUtf();
        }
    }

    public static final class Target {
        private static void registerGuard() {
            Highway.registerEntityType(Identifier.parse("probe:guard"), Guard.class,
                    EntityType.Builder.of(Guard::new, MobCategory.MONSTER));
        }

        private static EntityType<Warden> registerWarden() {
            return Highway.registerEntityType(Identifier.parse("probe:warden"), Warden.class,
                    EntityType.Builder.of(Warden::new, MobCategory.MONSTER));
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
            check(BuiltInRegistries.ITEM.getOptional(hiddenName).isEmpty() && Item.itemsList[hidden.blockID] == null
                    && !hidden.canBeCarried() && !hidden.canSilkHarvest(0) && hidden.getItemStacks().isEmpty()
                    && hidden.idPicked(null, 0, 0, 0) == 0 && hidden.dropBlockAsItself(null) == 0, "Block only");
            Registry.register(BuiltInRegistries.BLOCK, "probe:high", new Ore(server ? 4095 : 1024));
            var bindings = LegacyBindings.of(Item.class);
            for (int id = 256; id < 4096; id++) bindings.reserveSlot(id);
            if (server) for (int id = 4096; id < 32000; id++) bindings.reserveSlot(id);
            var split = Highway.registerBlock(Identifier.parse("probe:split"), Ore::new);
            var splitForm = Highway.getBlockItem(split).orElseThrow();
            check((!server || splitForm.itemID == 32000) && splitForm.itemID != split.blockID && splitForm.getBlock() == split
                    && split.createStackedBlock(0).getItem() == splitForm
                    && split.idPicked(null, 0, 0, 0) == splitForm.itemID, "Independent form");
            var ownerType = DataComponentType.<String>builder().networkSynchronized(ByteBufCodecs.STRING_UTF8).build();
            var pick = Registry.register(BuiltInRegistries.ITEM, "probe:pick", new Pick(server ? 5000 : 5001, ownerType));
            Registry.register(BuiltInRegistries.ITEM, "probe:arrow", new ItemArrow((server ? 5001 : 5000) - 256, Material.iron));
            var reserved = LegacyBindings.of(Block.class);
            // Simulate a populated registry without constructing 70,000 blocks or changing legacy limits.
            var reservations = LegacyBindings.class.getDeclaredField("reserved");
            reservations.setAccessible(true);
            ((java.util.BitSet) reservations.get(reserved)).set(256, 70000);
            var batch = Highway.batch();
            for (int i = 0; i < 768; i++) batch.item(Identifier.parse("probe:extra_" + i), ExtraItem::new);
            batch.register();
            if (!server) Highway.registerBlockOnly(Identifier.parse("probe:before_wide"), Ore::new);
            var wide = Highway.registerBlock(Identifier.parse("probe:wide"), Ore::new);
            if (server) Highway.registerBlockOnly(Identifier.parse("probe:before_wide"), Ore::new);
            check(wide.blockID == (server ? 70000 : 70001) && (!server || Highway.getBlockItem(wide).orElseThrow().itemID > 32767),
                    "Wide test slots");
            var map = Highway.registerItem(Identifier.parse("probe:map"), ProbeMap::new);
            check(!server || map.itemID > 32767, "Wide map fixture");
            var award = new Achievement(server ? 400 : 401, "probe:network", 0, 0, pick, null).registerAchievement();
            if (!server) registerGuard();
            var scout = Highway.registerEntityType(Identifier.parse("probe:scout"), Scout.class,
                    EntityType.Builder.of(Scout::new, MobCategory.MONSTER));
            var bolt = Highway.registerEntityType(Identifier.parse("probe:bolt"), Bolt.class,
                    EntityType.Builder.of(Bolt::new, MobCategory.MISC));
            if (server) registerGuard();
            int scoutId = BuiltInRegistries.ENTITY_TYPE.getId(scout);
            EntityType<Warden> warden = null;
            if (!server) warden = registerWarden();
            Highway.registerEntityType(Identifier.parse("probe:dummy_mob"), DummyMob.class,
                    EntityType.Builder.of(DummyMob::new, MobCategory.MONSTER));
            if (server) warden = registerWarden();
            int wardenId = BuiltInRegistries.ENTITY_TYPE.getId(warden);
            var color = IntegerProperty.create("color", 0, Boolean.getBoolean("probe.otherColors") ? 30 : 31);
            var init = (BlockInitialization) (Object) wide;
            init.highway$stateDefinition(new Property<?>[]{IntegerProperty.create("variant", 0, 15)}, new Property<?>[]{color});
            init.registerDefaultState(init.defaultBlockState().setValue(color, 7));
            Highway.preserveOnItem(wide, color);
            var level = DataComponentType.<Integer>builder().networkSynchronized(ByteBufCodecs.VAR_INT).build();
            var types = BuiltInRegistries.DATA_COMPONENT_TYPE;
            if (server) Registry.register(types, "probe:level", level);
            Registry.register(types, "probe:owner", ownerType);
            if (!server && !Boolean.getBoolean("probe.otherComponents")) Registry.register(types, "probe:level", level);
            BuiltInRegistries.freeze();
            var dir = Path.of(args[1]);
            var hello = RegistryHandshake.of(Packet.class);
            var wire = dir.resolve("play.bin");
            if (server) {
                var signatures = new ArrayList<>(hello.supportedMaps());
                signatures.addFirst(hello.signature());
                signatures.addFirst("FishModLoader");
                Files.write(dir.resolve("hello"), signatures);
                try (var out = new DataOutputStream(Files.newOutputStream(wire))) {
                    out.writeInt(ore.blockID);
                    out.writeInt(scoutId);
                    var awards = new HashMap<Achievement, WorldAchievement>();
                    awards.put(award, new WorldAchievement(award, "Alex", 9));
                    Packet.writePacket(new Packet1Login(7, WorldType.DEFAULT, EnumGameType.SURVIVAL, false, 0,
                            1, 128, 8, (byte) 0, awards, 196, 196, false, 1L, 2L), out);
                    var equipped = new ItemStack(pick);
                    equipped.stackTagCompound = new NBTTagCompound();
                    equipped.stackTagCompound.setInteger("legacy", 196);
                    equipped.set(level, 300);
                    equipped.set(ownerType, "铜剑");
                    writeSized(new Packet103SetSlot(1, 2, equipped), out);
                    checkComponentFrames(level);
                    checkPickupMetadata(level);
                    checkCooldowns();
                    var template = new ItemStack(Item.stick);
                    template.set(DataComponents.USE_REMAINDER, new UseRemainder(equipped));
                    var persisted = ItemStack.loadItemStackFromNBT(template.writeToNBT(new NBTTagCompound()))
                            .get(DataComponents.USE_REMAINDER).create();
                    check(!persisted.has(level) && persisted.stackTagCompound.getInteger("legacy") == 196,
                            "Persistent remainder must omit transient overrides");
                    var templateBytes = new ByteArrayOutputStream();
                    Packet.writeItemStack(template, new DataOutputStream(templateBytes));
                    var synced = Packet.readItemStack(new DataInputStream(new ByteArrayInputStream(templateBytes.toByteArray())));
                    check(synced.get(DataComponents.USE_REMAINDER).create().get(level) == 300,
                            "Network remainder lost synchronized overrides");
                    var creative = new ByteArrayOutputStream();
                    new Packet107CreativeSetSlot(3, equipped).writePacketData(new DataOutputStream(creative));
                    var received = new Packet107CreativeSetSlot();
                    received.readPacketData(new DataInputStream(new ByteArrayInputStream(creative.toByteArray())));
                    check(received.itemStack.getComponentsPatch().equals(equipped.getComponentsPatch()), "Creative slot");
                    Packet.writePacket(new Packet103SetSlot(1, 3, new ItemStack(split)), out);
                    writeSized(new Packet103SetSlot(1, 4, null), out);
                    var mob = new Packet24MobSpawn(scout.create(null));
                    mob.entity_id = 78901;
                    Packet.writePacket(mob, out);
                    var wardenEntity = warden.create(null);
                    wardenEntity.entityId = 78903;
                    wardenEntity.badge = 4242;
                    wardenEntity.label = "复杂生物";
                    var complexMob = new Packet24MobSpawn(wardenEntity);
                    wardenEntity.badge = 0;
                    wardenEntity.label = "";
                    int complexStart = out.size();
                    Packet.writePacket(complexMob, out);
                    check(out.size() - complexStart == complexMob.getPacketSize() + 1, "Complex mob spawn packet size");
                    var shot = bolt.create(null);
                    shot.entityId = 78902;
                    shot.charge = 123456;
                    shot.parts[0].entityId = 90210;
                    shot.parts[1].entityId = 81230;
                    var owner = scout.create(null);
                    owner.entityId = 78901;
                    var field = EntityThrowable.class.getDeclaredField("thrower");
                    field.setAccessible(true);
                    field.set(shot, owner);
                    shot.setPositionAndRotation(-3.25, 65, 4.5, 45, -45);
                    var entities = java.util.List.of(shot);
                    shot.category = MobCategory.MONSTER;
                    check(EntityBindings.countHostiles(entities,false,true)==1
                            && EntityBindings.countHostiles(entities,true,false)==0, "Dynamic hostile classification");
                    shot.category = MobCategory.WATER_AMBIENT;
                    check(EntityBindings.countHostiles(entities,true,true)==0
                            && EntityBindings.countPeaceful(entities,EnumCreatureType.aquatic.getCreatureClass())==1,
                            "Dynamic aquatic classification");
                    shot.category = MobCategory.MISC;
                    shot.setVelocity(0.5, -0.25, 1);
                    var entry = new EntityTrackerEntry(shot, 80, 3, true);
                    var spawn = EntityTrackerEntry.class.getDeclaredMethod("getPacketForThisEntity");
                    spawn.setAccessible(true);
                    var packet = (Packet) spawn.invoke(entry);
                    shot.charge = 0;
                    shot.parts[0].entityId = 777;
                    int start = out.size();
                    Packet.writePacket(packet, out);
            System.out.println("Highway " + packet.getClass().getSimpleName() + " bytes=" + (out.size() - start));
                    check(out.size() - start == packet.getPacketSize() + 1, "Spawn packet size");
                    var data = shot.getEntityData();
                    var stack = new ItemStack(pick);
                    stack.remove(ownerType);
                    data.set(Bolt.STACK, stack);
                    stack.stackSize = 8;
                    data.get(Bolt.STACK).stackSize = 9;
                    data.set(Bolt.OWNER, Optional.of(new UUID(4L, 5L)));
                    data.set(Bolt.STATE, BlockState.of(wide, 15).setValue(color, 23));
                    data.set(Bolt.RAW, (short) -1);
                    data.set(Bolt.SKIN, Identifier.parse("probe:skins/bolt"));
                    data.set(Bolt.ACTIVE, true);
                    data.set(Bolt.POWER, 77);
                    Packet.writePacket(new Packet40EntityMetadata(shot.entityId, shot.getDataWatcher(), true), out);
                    shot.getDataWatcher().unwatchAndReturnAllWatched();
                    data.set(Bolt.POWER, 77);
                    data.set(Bolt.STACK, stack.copy().setStackSize(1));
                    check(!data.isDirty(), "Unchanged metadata");
                    data.set(Bolt.POWER, 123);
                    check(data.isDirty(), "Dirty metadata");
                    Packet.writePacket(new Packet40EntityMetadata(shot.entityId, shot.getDataWatcher(), false), out);
                    data.set(Bolt.STATE, BlockState.AIR);
                    data.set(Bolt.STACK, null);
                    data.set(Bolt.OWNER, Optional.empty());
                    Packet.writePacket(new Packet40EntityMetadata(shot.entityId, shot.getDataWatcher(), false), out);
                    var scoutEgg = new ItemStack(Item.monsterPlacer, 2, scoutId);
                    ((MutableDataComponentHolder)(Object)scoutEgg).set(DataComponents.USE_REMAINDER, new UseRemainder(scoutEgg));
                    Packet.writePacket(new Packet103SetSlot(1, 5, scoutEgg), out);
                    Packet.writePacket(new Packet103SetSlot(1, 6, new ItemStack(Block.cloth, 1, 5)), out);
                    var spawner = new TileEntityMobSpawner();
                    spawner.getSpawnerLogic().setMobID("probe:scout");
                    Packet.writePacket(spawner.getDescriptionPacket(), out);
                    var change = new Packet53BlockChange();
                    ((StateChanges.Single) change).highway$state(BlockState.of(wide, 11).setValue(color, 19));
                    int changeStart = out.size();
                    Packet.writePacket(change, out);
                    System.out.println("Highway Packet53 bytes=" + (out.size() - changeStart));
                    var arrow = new Packet23VehicleSpawn();
                    arrow.type = 60;
                    arrow.throwerEntityId = 1;
                    arrow.arrow_item_id = 5001;
                    arrow.arrow_in_tile = wide.blockID;
                    arrow.arrow_in_data = 12;
                    Packet.writePacket(arrow, out);
                    var effect = new Packet61DoorChange(2001, 1, 2, 3, wide.blockID | 13 << 23 | 1 << 28, false);
                    Packet.writePacket(effect, out);
                    Packet.writePacket(new Packet91PlayerStat(StatList.mineBlockStatArray[ore.blockID], 37), out);
                    Packet.writePacket(new Packet93WorldAchievement(award, "Alex", 9), out);
                    var plain = new ItemStack(wide);
                    var colored = BlockItemState.capture(plain, BlockState.of(wide, 13).setValue(color, 21));
                    var saved = new NBTTagCompound();
                    colored.writeToNBT(saved);
                    check(!plain.hasTagCompound() && BlockItemState.restore(wide, plain, 0).getValue(color) == 7,
                            "Preserve source and defaults");
                    Packet.writePacket(new Packet103SetSlot(1, 7, ItemStack.loadItemStackFromNBT(saved)), out);
                    var mapPacket = new Packet131MapData((short) 0, (short) 321, new byte[]{9, 8, 7});
                    ((MapItemSlot) mapPacket).highway$mapItem(map.itemID);
                    writeSized(mapPacket, out);
                    var source = new Chunk(null, 2, 3);
                    var normal = new Chunk(null, 3, 3);
                    source.has_had_lighting_checked = normal.has_had_lighting_checked = true;
                    var promoted = source.getBlockStorageArray()[0] = new ExtendedBlockStorage(0, true);
                    normal.getBlockStorageArray()[0] = new ExtendedBlockStorage(0, true);
                    normal.getBlockStorageArray()[0].setExtBlockID(0, 0, 0, ore.blockID);
                    promoted.setExtBlockID(1, 0, 0, ore.blockID);
                    promoted.setExtBlockID(15, 15, 15, wide.blockID);
                    promoted.setExtBlockMetadata(15, 15, 15, 13);
                    ((WideSection) (Object) promoted).highway$store(15, 15, 15, BlockState.of(wide, 13).setValue(color, 21));
                    Files.write(dir.resolve("changes.bin"), StateChanges.encode(source, new short[]{(short) 0xff0f}, 1));
                    promoted.setExtBlocklightValue(15, 15, 15, 7);
                    var single = new Packet51MapChunk(source, false, 1);
                    single.compressPayload();
                    writeSized(single, out);
                    var bulk = new Packet56MapChunks(List.of(normal, source));
                    bulk.compressPayload();
                    writeSized(bulk, out);
                    out.writeInt(196);
                }
            } else {
                var signatures = Files.readAllLines(dir.resolve("hello"));
                var sig = signatures.get(1);
                check(hello.missingMaps(signatures).isEmpty(), "Missing mandatory registry declarations");
                if (Boolean.getBoolean("probe.otherComponents") || Boolean.getBoolean("probe.otherDefaults")) {
                    check(!hello.accepts(signatures), "Incompatible components accepted");
                    System.out.println("Highway rejected incompatible components");
                    return;
                }
                if (Boolean.getBoolean("probe.otherTags")) {
                    check(hello.accepts(signatures), "Bootstrap tags must not affect layout negotiation");
                    System.out.println("Highway accepted different bootstrap tags");
                    return;
                }
                if (Boolean.getBoolean("probe.otherColors")) {
                    check(!hello.accepts(signatures), "Incompatible state definition accepted");
                    System.out.println("Highway rejected incompatible state definition");
                    return;
                }
                if (Boolean.getBoolean("probe.extraField")) {
                    check(!hello.accepts(signatures), "Incompatible entity layout accepted");
                    System.out.println("Highway rejected incompatible entity layout");
                    return;
                }
                check(hello.accepts(signatures), "Handshake");
                var optional = List.of("fish-map/minecraft:block/mite:beacon_base",
                        "fish-map/minecraft:item/mite:beacon_payment", "fish-map/minecraft:item/mite:compostable",
                        "fish-map/minecraft:item/mite:recycling", "fish-map/minecraft:item/mite:tool_material",
                        "fish-map/minecraft:item/mite:nutrition", "fish-map/minecraft:item/mite:shelf_life");
                check(signatures.containsAll(optional) && hello.supportedMaps().containsAll(optional), "Missing MITE maps");
                var peer = new ArrayList<>(signatures);
                peer.removeAll(optional);
                check(hello.accepts(peer), "Optional MITE maps required");
                peer.set(1, sig.replace("/21/", "/20/"));
                check(sig.startsWith("fish-highway/21/") && !hello.accepts(peer), "Protocol version");
                peer.set(1, sig + "0");
                check(!hello.accepts(peer), "Malformed handshake");
                peer.remove(1);
                check(!hello.accepts(peer), "Missing handshake");
                peer.addAll(List.of(sig, sig));
                check(!hello.accepts(peer), "Duplicate handshake");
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
                    check(stack.myItemStack.getItem() == pick && stack.myItemStack.stackTagCompound.getInteger("legacy") == 196,
                            "Damageable item and shared NBT");
                    var holder = stack.myItemStack;
                    check(holder.get(level) == 300 && "铜剑".equals(holder.get(ownerType)), "Component remapping");
                    var form = (Packet103SetSlot) connection.read(null, in, socket);
                    check(form.myItemStack.getItem() == splitForm, "Block item");
                    check(((Packet103SetSlot) connection.read(null, in, socket)).myItemStack == null, "Empty slot");
                    var mob = (Packet24MobSpawn) connection.read(null, in, socket);
                    check(mob.type == scoutId && mob.entity_id == 78901
                            && EntityList.createEntityByID(mob.type, null).getType() == scout, "Mob spawn type");
                    var complexMob = (Packet24MobSpawn) connection.read(null, in, socket);
                    check(complexMob.type == wardenId && complexMob.entity_id == 78903, "Complex mob spawn type");
                    var spawnedWarden = (Warden) EntityList.createEntityByID(complexMob.type, null);
                    org.moddedmite.fishloader.builtin.highway.game.network.SpawnPayload
                            .applyMobComplexSpawn(spawnedWarden, complexMob);
                    check(spawnedWarden.badge == 4242 && "复杂生物".equals(spawnedWarden.label),
                            "Complex mob spawn data");
                    var custom = (Packet23VehicleSpawn) connection.read(null, in, socket);
                    var owner = scout.create(null);
                    owner.entityId = mob.entity_id;
                    var shot = (Bolt) EntitySpawn.create(custom, null, id -> id == owner.entityId ? owner : null);
                    check(shot.parts[0].entityId == 90210 && shot.parts[1].entityId == 81230, "Multipart spawn snapshot");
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
                    check(data.get(Bolt.STATE).getBlock() == wide && data.get(Bolt.STATE).getMetadata() == 15 && data.get(Bolt.STATE).getValue(color) == 23
                            && data.get(Bolt.STATE).identifier().equals(Identifier.parse("probe:wide"))
                            && data.get(Bolt.RAW) == -1 && data.get(Bolt.SKIN).equals(Identifier.parse("probe:skins/bolt")),
                            "Mapped block state and identifier");
                    check(full.entityId == shot.entityId && data.get(Bolt.ACTIVE) && data.get(Bolt.POWER) == 77
                            && "legacy".equals(shot.getDataWatcher().getWatchableObjectString(2)), "Inherited metadata");
                    check(!data.get(Bolt.STACK).has(ownerType), "Metadata component deletion");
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
                    check(((MutableDataComponentHolder)(Object)egg).get(DataComponents.USE_REMAINDER).create().getItemSubtype() == scoutId,
                            "Incoming remainder egg");
                    check(replySubtype(connection, egg) == remoteScout && egg.getItemSubtype() == scoutId
                            && replySubtype(new RegistryConnection(), egg) == scoutId, "Outgoing egg isolation");
                    var cloth = ((Packet103SetSlot) connection.read(null, in, socket)).myItemStack;
                    check(cloth.getItemSubtype() == 5 && replySubtype(connection, cloth) == 5, "Ordinary subtype");
                    var tile = (Packet132TileEntityData) connection.read(null, in, socket);
                    check(tile.actionType == 1 && "probe:scout".equals(tile.data.getString("EntityId"))
                            && TileEntity.createAndLoadEntity(tile.data) instanceof TileEntityMobSpawner,
                            "Spawner update");
                    var change = (Packet53BlockChange) connection.read(null, in, socket);
                    check(change.type == wide.blockID && change.metadata == 11 && ((StateChanges.Single) change).highway$state().getValue(color) == 19, "Block-only change");
                    var arrow = (Packet23VehicleSpawn) connection.read(null, in, socket);
                    check(arrow.arrow_item_id == 5000 && arrow.arrow_in_tile == wide.blockID && arrow.arrow_in_data == 12,
                            "Arrow spawn");
                    var effect = (Packet61DoorChange) connection.read(null, in, socket);
                    check(effect.auxData == (wide.blockID | 13 << 23 | 1 << 28), "Break effect flags and metadata");
                    var stat = (Packet91PlayerStat) connection.read(null, in, socket);
                    var bytes = new ByteArrayOutputStream();
                    stat.writePacketData(new DataOutputStream(bytes));
                    var statData = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
                    check(statData.readInt() == StatList.mineBlockStatArray[ore.blockID].statId && statData.readInt() == 37,
                            "Mined statistic");
                    var won = (Packet93WorldAchievement) connection.read(null, in, socket);
                    var wideStack = ((Packet103SetSlot) connection.read(null, in, socket)).myItemStack;
                    var placed = BlockItemState.restore(wide, wideStack, 3);
                    check(placed.getMetadata() == 3 && placed.getValue(color) == 21, "Item placement state");
                    var invalid = wideStack.copy();
                    invalid.getTagCompound().getCompoundTag(BlockItemState.TAG).getCompoundTag("Properties").setString("color", "42");
                    try {
                        BlockItemState.restore(wide, invalid, 3);
                        throw new AssertionError("Invalid carried property");
                    } catch (IllegalArgumentException expected) {
                        check(placed.getValue(color) == 21, "Invalid item changed state");
                    }
                    check(wideStack.getItem() == Highway.getBlockItem(wide).orElseThrow()
                            && reply(connection, wideStack) > 32767, "Wide item mapping");
                    var mapPacket = (Packet131MapData) connection.read(null, in, socket);
                    check(((MapItemSlot) mapPacket).highway$mapItem() == map.itemID && mapPacket.uniqueID == 321
                            && java.util.Arrays.equals(mapPacket.itemData, new byte[]{9, 8, 7}), "Wide map item");
                    var single = (Packet51MapChunk) connection.read(null, in, socket);
                    var bulk = (Packet56MapChunks) connection.read(null, in, socket);
                    check(won.achievement == award && won.day == 9 && in.readInt() == 196 && in.read() == -1, "Packet framing");
                    byte[] updates = Files.readAllBytes(dir.resolve("changes.bin"));
                    connection.process(new Packet53BlockChange() {
                        @Override public void processPacket(NetHandler unused) {
                            var ids = RegistryConnection.ids();
                            var tagId = net.minecraft.resources.Identifier.parse("test:remote");
                            var payload = new net.minecraft.tags.TagNetworkSerialization.NetworkPayload(java.util.Map.of(
                                    tagId, it.unimi.dsi.fastutil.ints.IntList.of(remote, -1, 4095)));
                            var key = net.minecraft.core.registries.Registries.BLOCK;
                            var members = ids.localTags(key, payload).resolve(net.minecraft.core.registries.BuiltInRegistries.BLOCK)
                                    .tags().get(net.minecraft.tags.TagKey.create(key, tagId));
                            check(members.size() == 2 && members.getFirst().value() == ore &&
                                    members.getLast().value().blockID == 1024, "Negotiated block tag slots");
                            var section = new ExtendedBlockStorage(0, true);
                            section.setExtBlockID(0, 0, 0, remote);
                            section.setExtBlockID(1, 0, 0, 4095);
                            ids.section(section);
                            check(section.getExtBlockID(0, 0, 0) == ore.blockID
                                    && section.getExtBlockID(1, 0, 0) == 1024, "Chunk nibbles");
                            var target = new Chunk(null, 2, 3);
                            ((ChunkPalettes.Carrier) single).highway$palettes(0).fill(target,
                                    single.getUncompressedChunkData(), single.yChMin, single.yChMax, single.includeInitialize);
                            checkChunk(target, ore, wide);
                            for (int i = 0; i < 2; i++) {
                                ((ChunkPalettes.Carrier) bulk).highway$palettes(i).fill(target, bulk.getChunkCompressedData(i),
                                        bulk.field_73590_a[i], bulk.field_73588_b[i], true);
                                if (i == 0) check(target.getBlockID(0, 0, 0) == ore.blockID
                                        && target.getBlockID(15, 15, 15) == 0, "Reset promoted section");
                                else checkChunk(target, ore, wide);
                            }
                            StateChanges.decode(updates, 1, 2, 3, (x, y, z, state) ->
                                    check(x == 47 && y == 15 && z == 63 && state.getBlock() == wide
                                            && state.getValue(color) == 21, "Multi-block change"));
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
                // Protocol 21 uses a big-endian magic followed by the raw 32-byte handshake digest.
                var oldHeader = new ByteArrayOutputStream();
                var legacy = new DataOutputStream(oldHeader);
                legacy.writeInt(0x46485715);
                String signature = RegistryHandshake.of(Packet.class).signature();
                legacy.write(java.util.HexFormat.of().parseHex(signature.substring(signature.lastIndexOf('/') + 1)));
                check(java.util.Arrays.equals(oldHeader.toByteArray(), java.util.Arrays.copyOf(bad, 36)), "Protocol 21 header");
                for (int length : new int[]{0, 3, 4, 35, bad.length - 1}) {
                    reject(java.util.Arrays.copyOf(bad, length));
                }
                bad[3] ^= 1;
                reject(bad);
                bad[3] ^= 1;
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
                java.util.Arrays.fill(bad, 36, 40, (byte) 0);
                reject(bad);
            }
            System.out.println("Highway network " + args[0] + " verified");
        }

        private static void checkPickupMetadata(DataComponentType<Integer> level) {
            var server = new EntityItem(null);
            var client = new EntityItem(null);
            for (boolean full : new boolean[]{true, false}) {
                var seeds = new ItemStack(Item.seeds, full ? 2 : 1);
                seeds.set(level, 300);
                server.setEntityItemStack(seeds);
                var packet = new Packet40EntityMetadata(server.entityId, server.getDataWatcher(), full);
                // MemoryConnection delivers the packet directly, without a codec round trip.
                client.getDataWatcher().updateWatchedObjectsFromList(packet.getMetadata());
                server.getEntityItem().stackSize = 0;
                var pickup = client.getEntityItem();
                check(pickup.getItem() == Item.seeds && pickup.stackSize == (full ? 2 : 1)
                        && pickup.get(level) == 300, "Pickup lost its stack after inventory insertion");
            }
        }

        private static void checkCooldowns() throws Exception {
            var group = java.util.Optional.of(net.minecraft.resources.Identifier.parse("probe:shared"));
            var first = new ItemStack(Item.stick);
            var other = new ItemStack(Item.clay);
            first.set(DataComponents.USE_COOLDOWN, new net.minecraft.world.item.component.UseCooldown(.4f, group));
            other.set(DataComponents.USE_COOLDOWN, new net.minecraft.world.item.component.UseCooldown(.2f, group));
            var tracker = new net.minecraft.world.item.ItemCooldowns(WorldEventChecks.shell(ServerPlayer.class));
            tracker.addCooldown(first, 8);
            tracker.tick();
            tracker.tick();
            var moved = new net.minecraft.world.item.ItemCooldowns(WorldEventChecks.shell(ServerPlayer.class));
            moved.copyFrom(tracker);
            check(moved.getCooldownPercent(other, 0) == .75f, "Group progress reset on transfer");
            moved.addCooldown(other, 2);
            moved.tick();
            check(moved.getCooldownPercent(first, 0) == .5f, "Group refresh");
            moved.tick();
            check(!moved.isOnCooldown(first) && tracker.isOnCooldown(first), "Group expiry or clone isolation");
            tracker.removeCooldown(group.get());
            check(!tracker.isOnCooldown(other), "Group removal");
        }

        private static void checkComponentFrames(DataComponentType<Integer> level) throws IOException {
            var bytes = new ByteArrayOutputStream();
            var patch = DataComponentPatch.builder().remove(level).build();
            ComponentNetwork.write(new DataOutputStream(bytes), patch);
            var frame = bytes.toByteArray();
            check(frame.length == ComponentNetwork.size(patch) && patch.equals(ComponentNetwork.read(
                    new DataInputStream(new ByteArrayInputStream(frame)))), "Removal frame");
            var duplicate = java.util.Arrays.copyOf(frame, frame.length * 2 - 1);
            System.arraycopy(frame, 1, duplicate, frame.length, frame.length - 1);
            duplicate[0] *= 2;
            var unknown = frame.clone();
            unknown[2] = 'x';
            var badFlag = frame.clone();
            badFlag[badFlag.length - 1] = 2;
            for (byte[] invalid : new byte[][]{duplicate, unknown, badFlag, new byte[]{-128, -128, 4},
                    java.util.Arrays.copyOf(frame, frame.length - 1)}) {
                try {
                    ComponentNetwork.read(new DataInputStream(new ByteArrayInputStream(invalid)));
                    throw new AssertionError("Invalid component frame accepted");
                } catch (IOException expected) {
                    // Reject the entire patch.
                }
            }
        }

        private static void checkChunk(Chunk chunk, Block ore, Block wide) {
            var section = chunk.getBlockStorageArray()[0];
            check(chunk.getBlockID(1, 0, 0) == ore.blockID && chunk.getBlockID(15, 15, 15) == wide.blockID
                    && ((WideSection) (Object) section).highway$state(15, 15, 15).extension() == 21
                    && section.getExtBlockMetadata(15, 15, 15) == 13 && section.getExtBlocklightValue(15, 15, 15) == 7,
                    "Wide chunk contents");
        }

        private static void writeSized(Packet packet, DataOutputStream out) throws IOException {
            int start = out.size();
            Packet.writePacket(packet, out);
            System.out.println("Highway " + packet.getClass().getSimpleName() + " bytes=" + (out.size() - start));
            check(out.size() - start == packet.getPacketSize() + 1, packet.getClass().getSimpleName() + " size");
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
            return in.readInt();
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

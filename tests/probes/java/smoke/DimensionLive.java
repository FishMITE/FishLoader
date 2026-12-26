package smoke;

import java.io.*;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.attachment.AttachmentType;
import com.mojang.serialization.Codec;
import net.neoforged.neoforge.registries.DeferredItem;
import org.moddedmite.fishloader.api.event.ModEvents;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.neoforged.neoforge.common.extensions.*;
import net.neoforged.neoforge.capabilities.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.worldgen.game.*;
import org.moddedmite.fishloader.builtin.dimensions.game.*;
import org.moddedmite.fishloader.builtin.highway.game.TerrainPass;

public final class DimensionLive implements ModInitializer {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("dimension_live");
    public static final DeferredItem<Item> TOKEN = ITEMS.registerSimpleItem("token", p -> p.stacksTo(16));
    private static final Map<Identifier,NoiseBasedChunkGenerator<BlockState>> generators = new HashMap<>();

    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "dimension_live");
    public static final java.util.function.Supplier<AttachmentType<Integer>> MARKER =
            TYPES.register("marker", () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT.fieldOf("value")).copyOnDeath()
                    .sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    public static final java.util.function.Supplier<AttachmentType<Integer>> PRIVATE =
            TYPES.register("private", () -> AttachmentType.builder(() -> 0)
                    .sync((holder, player) -> holder == player, net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    private static final java.util.function.Supplier<AttachmentType<Integer>> TEMP =
            TYPES.register("temporary", () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT.fieldOf("value")).build());

    private static final EntityCapability<Integer, Void> PLAYER_MARKER =
            EntityCapability.createVoid(Identifier.parse("dimension_live:marker"), Integer.class);
    private static final BlockCapability<String, Direction> FURNACE_SIDE =
            BlockCapability.createSided(Identifier.parse("dimension_live:side"), String.class);

    public static void clones(net.minecraft.server.MinecraftServer server) {
        var world = server.worldServerForDimension(0);
        var local = new org.moddedmite.fishloader.builtin.highway.game.ClientAttachmentFile();
        local.bind(java.nio.file.Path.of("."), "probe");
        local.get().setData(MARKER, 77);
        local.get().setData(TEMP, 33);
        local.close();
        var reopened = new org.moddedmite.fishloader.builtin.highway.game.ClientAttachmentFile();
        reopened.bind(java.nio.file.Path.of("."), "probe");
        if (reopened.get().hasData(MARKER) || reopened.get().getData(TEMP) != 33)
            throw new AssertionError("Client session filtering");
        reopened.close();
        var original = new ServerPlayer(server, world, "AttachProbe", new ItemInWorldManager(world));
        original.setData(MARKER, 7);
        original.setData(TEMP, 8);
        if (!Integer.valueOf(7).equals(((IEntityExtension) (Object) original).getCapability(PLAYER_MARKER)))
            throw new AssertionError("Player capability");
        var level = (ILevelExtension) world;
        var pos = new BlockPos(8, 190, 8);
        int[] notices = {0};
        var far = new BlockPos(-160000, 64, 160000);
        var unloaded = BlockCapabilityCache.create(FURNACE_SIDE, world, far, Direction.NORTH);
        if (unloaded.getCapability() != null || world.blockExists(far.getX(), far.getY(), far.getZ()))
            throw new AssertionError("Cache loaded remote chunk");
        var once = BlockCapabilityCache.create(FURNACE_SIDE, world, pos, Direction.DOWN,
                () -> false, () -> { throw new AssertionError("Invalid listener received notification"); });
        once.getCapability();
        level.invalidateCapabilities(pos);
        try {
            once.getCapability();
            throw new AssertionError("Invalid cache accepted query");
        } catch (IllegalStateException expected) {}
        var cache = BlockCapabilityCache.create(FURNACE_SIDE, world, pos, Direction.UP,
                () -> true, () -> notices[0]++);
        world.getChunkFromChunkCoords(0, 0);
        if (cache.getCapability() != null) throw new AssertionError("Expected empty cache");
        world.setBlock(8, 190, 8, Block.furnaceIdle.blockID, 0, 2);
        if (!"UP".equals(level.getCapability(FURNACE_SIDE, pos, Direction.UP))
                || !"DOWN".equals(level.getCapability(FURNACE_SIDE, pos,
                        BlockState.of(Block.furnaceIdle, 0), world.getBlockTileEntity(8, 190, 8), Direction.DOWN)))
            throw new AssertionError("Furnace capability");
        if (notices[0] != 1 || !"UP".equals(cache.getCapability())) throw new AssertionError("Placement cache");
        level.invalidateCapabilities(pos);
        level.invalidateCapabilities(pos);
        if (notices[0] != 2 || !"UP".equals(cache.getCapability())) throw new AssertionError("Manual invalidation");
        world.setBlockMetadataWithNotify(8, 190, 8, world.getBlockMetadata(8, 190, 8) ^ 1, 2);
        if (notices[0] != 3 || !"UP".equals(cache.getCapability())) throw new AssertionError("Metadata cache");
        world.setBlockTileEntity(8, 190, 8, new TileEntityFurnace());
        if (notices[0] != 4 || !"UP".equals(cache.getCapability())) throw new AssertionError("Tile cache");
        world.setBlock(8, 190, 8, 0, 0, 2);
        if (notices[0] != 5 || cache.getCapability() != null) throw new AssertionError("Removal cache");
        if (level.getCapability(FURNACE_SIDE, pos, Direction.UP) != null)
            throw new AssertionError("Removed furnace capability");
        for (boolean keep : new boolean[]{false, true}) {
            var next = new ServerPlayer(server, world, "AttachProbe", new ItemInWorldManager(world));
            next.clonePlayer(original, keep);
            if (next.getData(MARKER) != 7 || next.hasData(TEMP) != keep || keep && next.getData(TEMP) != 8)
                throw new AssertionError("Attachment clone keep=" + keep);
        }
    }

    public static void compare(World world, Chunk chunk, boolean reload) {
        int id = world.getDimensionId();
        if (!reload && id == 3) world.getSessionData().setData(MARKER, 91);
        if (world.getSessionData().getData(MARKER) != 91) throw new AssertionError("Session persistence");
        if (reload) {
            if (world.getData(MARKER) != id || chunk.getData(MARKER) != id + 10)
                throw new AssertionError("Attachment reload " + id);
        } else {
            if (world.hasData(MARKER) || chunk.hasData(MARKER)) throw new AssertionError("Shared attachments");
            world.setData(MARKER, id);
            chunk.setData(MARKER, id + 10);
        }
        var key = Dimensions.layout().keys().get(world.getDimensionId());
        var generator = generators.get(key);
        var expected = new BlockState[65536];
        Arrays.fill(expected,BlockState.AIR);
        generator.generate(0,0,(x,y,z,state) -> expected[(z*16+x)*256+y] = state);
        var terrain = new TerrainPass.Terrain(chunk);
        for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
            int top = 0;
            for (int y=0;y<256;y++) {
                var state = expected[(z*16+x)*256+y];
                if (reload && x==8 && z==8 && y==160) { top=161; continue; }
                if (!terrain.get(x,y,z).equals(state))
                    throw new AssertionError("Block mismatch "+key+" "+x+","+y+","+z);
                if (!state.isAir()) top=y+1;
            }
            if (chunk.getHeightValue(x,z)!=top) throw new AssertionError("Height "+key+" "+chunk.getHeightValue(x,z)+" expected "+top);
            if (chunk.getSavedLightValue(EnumSkyBlock.Sky,x,200,z)!=15) throw new AssertionError("Skylight "+key);
            if ((chunk.getBiomeArray()[z*16+x]&255)!=BiomeGenBase.plains.biomeID) throw new AssertionError("Biome "+key);
        }
        System.out.println("Dimension comparison "+key+" "+generator.lastGeneration().orElseThrow());
    }

    private static int stage = Boolean.getBoolean("probe.reload") ? 3 : 0;
    public static void travel(net.minecraft.server.MinecraftServer server) {
        var dir = java.nio.file.Path.of(System.getProperty("probe.liveDir"));
        if (java.nio.file.Files.exists(dir.resolve("stop"))) { server.initiateShutdown(); return; }
        if (java.nio.file.Files.exists(dir.resolve("missing"))) return;
        var manager = server.getConfigurationManager();
        if (manager.playerEntityList.isEmpty() || stage>=4) return;
        var player = manager.getPlayerForUsername("LampProbe");
        if (player==null) return;
        if (stage==0 && !java.nio.file.Files.exists(dir.resolve("together"))) return;
        if (stage==1 && !java.nio.file.Files.exists(dir.resolve("separated"))) return;
        if (!java.nio.file.Files.exists(dir.resolve("seen-"+stage))) return;
        var ridge = Identifier.parse("probe:ridge");
        var basin = Identifier.parse("probe:basin");
        java.util.function.BiPredicate<ServerPlayer,Identifier> allow = (p,k) -> true;
        var at = new PlayerTravel.Position(8.5,161,8.5);
        var previous = player.worldObj;
        if (stage==0) {
            if (PlayerTravel.scaled(player,ridge,(p,k)->false)!=PlayerTravel.Result.DENIED
                    || PlayerTravel.teleport(player,ridge,new PlayerTravel.Position(Double.NaN,161,8),allow)!=PlayerTravel.Result.OUTSIDE
                    || PlayerTravel.teleport(player,ridge,at,allow)!=PlayerTravel.Result.UNSAFE
                    || player.dimension!=3 || player.worldObj!=previous) throw new AssertionError("Preflight");
            player.inventory.setInventorySlotContents(5,new ItemStack(Block.brick,3));
            player.inventory.setInventorySlotContents(6,TOKEN.toStack(2));
            for (int x=3;x<=4;x++) for (int z=3;z<=4;z++)
                server.worldServerForDimension(4).setBlock(x,160,z,Block.stone.blockID,0,2);
            InteractionLive.player(player);
            EventLive.cancelTravel(() -> {
                if (PlayerTravel.scaled(player,ridge,allow) != PlayerTravel.Result.DENIED || player.worldObj != previous)
                    throw new AssertionError("Canceled travel");
            });
            var result = PlayerTravel.scaled(player,ridge,allow);
            if (result!=PlayerTravel.Result.MOVED || player.posX!=4.25 || player.posZ!=4.25 || player.posY!=161)
                throw new AssertionError("Scale "+result+" "+player.posX+","+player.posY+","+player.posZ);
        } else if (stage==1 || stage==2) {
            if (stage==1) {
                var home = server.worldServerForDimension(0);
                var spawn = home.getSpawnPoint();
                home.setBlock(spawn.posX,160,spawn.posZ,Block.planks.blockID,0,2);
                at = new PlayerTravel.Position(spawn.posX+.5,161,spawn.posZ+.5);
                try { java.nio.file.Files.writeString(dir.resolve("spawn"),spawn.posX+" "+spawn.posZ); }
                catch (IOException e) { throw new UncheckedIOException(e); }
            }
            var result = PlayerTravel.teleport(player,stage==1 ? PlayerTravel.OVERWORLD : basin,at,allow);
            if (result!=PlayerTravel.Result.MOVED || player.posX!=at.x() || player.posZ!=at.z() || player.posY!=161)
                throw new AssertionError("Explicit "+result);
        } else {
            var token = player.inventory.getInventorySlotContents(6);
            if (token == null || token.getItem() != TOKEN.get() || token.stackSize != 2)
                throw new AssertionError("Deferred item lost on server restart");
            System.out.println("Deferred item restored");
            player.setHealth(0);
            var replacement = manager.respawnPlayer(player,3,false);
            EventLive.check(0,1);
            replacement.playerNetServerHandler.playerEntity = replacement;
            if (replacement.dimension!=0 || replacement.worldObj!=server.worldServerForDimension(0))
                throw new AssertionError("Respawn");
            stage++;
            return;
        }
        if (previous.playerEntities.contains(player) || !player.worldObj.playerEntities.contains(player)
                || player.inventory.getInventorySlotContents(5).stackSize!=3) throw new AssertionError("Transfer state");
        EventLive.check(stage+1,0);
        System.out.println("Transfer verified "+stage++);
    }

    public static void verifyLogin() {
        try {
            var out = new ByteArrayOutputStream();
            var table = DimensionLogin.snapshot();
            table.write(new DataOutputStream(out));
            byte[] data = out.toByteArray();
            if (data.length!=table.size()) throw new AssertionError();
            DimensionLogin.read(new DataInputStream(new ByteArrayInputStream(data)));
            for (int index : new int[]{0,1,2,data.length-1,data.length-19,data.length-18,data.length-22-"probe:ridge".length()}) {
                byte[] bad = data.clone();
                bad[index] = (byte)(index==data.length-22-"probe:ridge".length()?3:255);
                try {
                    DimensionLogin.read(new DataInputStream(new ByteArrayInputStream(bad)));
                    throw new AssertionError("Accepted bad login "+index);
                } catch (IOException expected) {}
            }
            try {
                DimensionLogin.read(new DataInputStream(new ByteArrayInputStream(data,0,data.length-1)));
                throw new AssertionError("Accepted truncated login");
            } catch (IOException expected) {}
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static WorldgenPacks.Snapshot<BlockState> load(WorldgenPacks<BlockState>.Session session,
                                                            List<WorldgenPacks.Pack> roots, boolean missing) throws IOException {
        // Simulate an absent optional mod through the same filtering path as a normal reload.
        if (missing) return session.load(roots, net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY,
                candidate -> {}).snapshot();
        return session.load(roots, candidate -> {}).snapshot();
    }

    public void onInitialize() {
        ModEvents.get("dimension_live").addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerEntity(PLAYER_MARKER, EntityTypes.PLAYER, (player, ignored) -> player.getData(MARKER));
            var furnace = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE
                    .getValueOrThrow(Identifier.parse("minecraft:furnace"));
            event.registerBlockEntity(FURNACE_SIDE, furnace, (tile, side) -> side.name());
        });
        TYPES.register(ModEvents.get("dimension_live"));
        ITEMS.register(ModEvents.get("dimension_live"));
        var signal = net.neoforged.neoforge.registries.datamaps.DataMapType.builder(
                Identifier.parse("probe:signal"), net.minecraft.core.registries.Registries.ITEM,
                com.mojang.serialization.Codec.INT).synced(com.mojang.serialization.Codec.INT, true).build();
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent.class, e -> e.register(signal));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent.class, e -> {
                    if (e.getCause() == net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent.UpdateCause.CLIENT_SYNC)
                        e.ifRegistry(net.minecraft.core.registries.Registries.ITEM, items -> {
                            if (!Integer.valueOf(42).equals(TOKEN.getData(signal))) throw new AssertionError("Missing signal");
                            System.out.println("Data map sync verified");
                        });
                });
        EventLive.install();
        Dimensions.reserve(2);
        var data = Loader.getInstance().getModContainer("dimension_live").orElseThrow().findPath("data").orElseThrow();
        var roots = WorldgenPacks.discover(Map.of("dimension_live",List.of(data)),Set.of("dimension_live"),List.of());
        Dimensions.register(save -> {
            var states = List.of(BlockState.AIR,BlockState.of(Block.stone,0),BlockState.of(Block.bedrock,0),
                    BlockState.of(Block.waterStill,0),BlockState.of(Block.lavaStill,0),
                    BlockState.of(Block.planks,2),BlockState.of(Block.brick,0),BlockState.of(Block.dirt,0));
            var palette = new ChunkTerrainBuilder.Palette<>(states.get(0),states.get(3),states.get(4),states.get(1),
                    s -> !s.isAir() && s != states.get(3) && s != states.get(4),states.get(2)::equals);
            var names = List.of("air","rock","base","water","lava","plank","brick","dirt");
            var packs = new WorldgenPacks<BlockState>(id -> states.get(names.indexOf(id.getPath())),DensityTypes::new);
            String live = System.getProperty("probe.liveDir");
            boolean missing = live != null && java.nio.file.Files.exists(java.nio.file.Path.of(live, "missing"));
            Map<Identifier,Dimensions.Factory> factories = new HashMap<>();
            try (var session = packs.session(0,WorldgenRandom.Algorithm.LEGACY)) {
                var snapshot = load(session, roots, missing);
                for (var key : snapshot.lookup().registryOrThrow(WorldgenRegistries.LEVEL_STEM.key()).keySet()) {
                    factories.put(key,new GeneratedTerrain<BlockState,Identifier>(seed -> {
                        try (var bound = packs.session(seed,WorldgenRandom.Algorithm.LEGACY)) {
                            var generator = new NoiseBasedChunkGenerator<>(load(bound, roots, missing),key,states,palette,-8);
                            generators.put(key,generator);
                            return generator;
                        } catch (IOException e) { throw new UncheckedIOException(e); }
                    },Map.of(Identifier.parse("probe:plain"),BiomeGenBase.plains),
                            chunk -> new TerrainPass.Terrain(chunk)::set));
                }
            }
            return factories;
        });
    }
}

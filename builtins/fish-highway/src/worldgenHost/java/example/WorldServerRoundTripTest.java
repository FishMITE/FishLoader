package example;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;

import java.nio.file.Files;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MiteDataComponents;
import net.minecraft.core.component.predicates.DataComponentPredicates;
import net.minecraft.advancements.predicates.DataComponentMatchers;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.advancements.predicates.PredicateTargets;
import net.minecraft.data.recipes.ComponentData;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.IntersectionIngredient;
import net.neoforged.neoforge.fluids.crafting.CompoundFluidIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.minecraft.world.item.alchemy.PotionContents;
import org.moddedmite.fishloader.builtin.highway.game.network.BookEdit;
import java.nio.file.Path;
import net.minecraft.world.level.chunk.*;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenChunkData;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import net.minecraft.network.protocol.PacketFlow;
import org.moddedmite.fishloader.builtin.highway.game.network.CraftingSession;
import net.minecraft.world.item.crafting.CraftingPlan;
import java.util.*;
import net.minecraft.world.level.levelgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.*;
import net.fabricmc.api.ModInitializer;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.core.SectionPos;
import org.moddedmite.fishloader.builtin.highway.game.serialization.PoiSectionStorage;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockStateAccess;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.*;

public final class WorldServerRoundTripTest implements ModInitializer {
    private static final String PASS = System.getProperty("worldgen.pass");
    private static final HeightRange RANGE = new HeightRange(-64,384);
    private static final Identifier KEY = Identifier.parse("test:markers");
    private static final Identifier BIOME = Identifier.parse("probe:grass");

    private static final Identifier NOISE = Identifier.parse("test:noise");
    private static final Identifier CAVE = Identifier.parse("test:cave");
    private static final int[] MARKERS = {-64,-1,0,255,256,319};

    private static List<BlockState> states() {
        return List.of(BlockState.AIR, BlockState.of(Block.stone,0),BlockState.of(Block.cobblestone,0),
                BlockState.of(Block.oreGold,0),BlockState.of(Block.oreIron,0),
                BlockState.of(Block.oreCoal,0),BlockState.of(Block.oreDiamond,0),BlockState.of(Block.chest,2),BlockState.of(Block.waterStill,0));
    }

    private static ChunkGeneratorFactory noise() {
        var rock = BlockState.of(Block.stone,0);
        var water = BlockState.of(Block.waterStill,0);
        var lava = BlockState.of(Block.lavaStill,0);
        var states = List.of(BlockState.AIR,rock,water,lava);
        var palette = new ChunkTerrainBuilder.Palette<>(BlockState.AIR,water,lava,rock,rock::equals,s -> false);
        var layout = new DimensionManifest.Layout(new HeightRange(0,256),new HeightRange(0,128),
                256,false,false,0,"minecraft:noise",1,1,"2".repeat(64));
        return new ChunkGeneratorFactory(layout,seed -> {
            var loader = new WorldgenPacks<BlockState>(id -> rock,DensityTypes::new);
            var pack = new WorldgenPacks.Pack("sample",Path.of(System.getProperty("worldgen.pack")),0);
            try (var session = loader.session(seed,WorldgenRandom.Algorithm.LEGACY)) {
                var loaded = session.load(List.of(pack),l -> {});
                return new NoiseBasedChunkGenerator<>(loaded.snapshot(),NOISE,states,palette,-64);
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
        },Map.of(CAVE,BiomeGenBase.plains),states);
    }

    private static void check(boolean success,String field) {
        if (!success) throw new AssertionError(field);
    }

    private static final class Marker extends Block implements net.neoforged.neoforge.common.extensions.IBlockExtension {
        @Override public PathType getBlockPathType(BlockState state, IBlockAccess view, BlockPos pos, Entity entity) {
            return state.getValue(ACTIVE) ? PathType.OPEN : PathType.BLOCKED;
        }
        @Override public PathType getAdjacentBlockPathType(BlockState state, IBlockAccess view, BlockPos pos, Entity entity, PathType original) {
            return state.getValue(ACTIVE) ? PathType.FENCE : original;
        }
        @Override public boolean canConnectRedstone(BlockState state, IBlockAccess view, BlockPos pos, int side) { return side == 1; }
        @Override public boolean shouldCheckWeakPower(BlockState state, World world, BlockPos pos, EnumFace face) { return false; }
        @Override public int isProvidingWeakPower(IBlockAccess view, int x, int y, int z, int side) { return 9; }
        @Override public float getEnchantPowerBonus(BlockState state, IBlockAccess view, BlockPos pos) { return 1.5F; }
        @Override public ChunkCoordinates getRespawnPosition(BlockState state, World world, BlockPos pos, boolean forced) {
            return new ChunkCoordinates(pos.getX(),pos.getY()+1,pos.getZ());
        }
        @Override public boolean supportsExternalFaceHiding(BlockState state) { return true; }
        @Override public boolean hidesNeighborFace(IBlockAccess view, BlockPos pos, BlockState state, BlockState neighbor, EnumFace side) {
            return side == EnumFace.WEST;
        }
        @Override public boolean canHarvestBlock(BlockState state, World world, BlockPos pos, EntityPlayer player) { return true; }
        @Override public int getExpDrop(BlockState state, World world, BlockPos pos, TileEntity tile, Entity breaker, ItemStack tool) {
            return state.getValue(ACTIVE) ? 5 : 0;
        }
        @Override public int dropBlockAsEntityItem(BlockBreakInfo info) {
            dropXpOnBlockBreak(info.world,info.x,info.y,info.z,10);
            return 0;
        }
        static final BooleanProperty ACTIVE = BooleanProperty.create("active");
        Marker() { super(BlockBehaviour.Properties.of().material(Material.stone).extendedStateProperties(ACTIVE)); setTextureName("stone"); }
    }

    private static final class Cargo extends Block implements net.minecraft.world.level.block.EntityBlock, net.neoforged.neoforge.common.extensions.IBlockExtension {
        Cargo() {
            super(BlockBehaviour.Properties.of().material(Material.stone).extendedStateProperties(Marker.ACTIVE));
            setTextureName("stone");
        }
        @Override public boolean canMoveBlockEntity(BlockState state, World world, BlockPos pos) { return true; }
    }
    public static final class CargoTile extends TileEntity implements net.neoforged.neoforge.common.extensions.IBlockEntityExtension {
        int loads, removals;
        @Override public void onLoad() { loads++; }
        @Override public void onRemoved() { removals++; }
    }
    private Cargo cargo;
    private Marker marker;
    private int terrainCalls;
    private static int digEvents,useEvents;
    public void onInitialize() {
        OverworldBiomeTest.register();
        ActivityTimelineHostTest.register();
        MobEffectHostTest.register();
        if (!"live".equals(PASS)) {
            // Enable the optional menu channel without constructing a client screen.
            var menus = net.neoforged.neoforge.registries.DeferredRegister.create(
                    net.minecraft.core.registries.Registries.MENU,"worldgen_probe");
            menus.register("barrier", () -> new net.minecraft.world.inventory.MenuType<>((id,inv) -> null));
            menus.register(org.moddedmite.fishloader.api.event.ModEvents.container("worldgen_probe").getEventBus());
        }
        var slots = org.moddedmite.fishloader.builtin.highway.api.LegacyBindings.of(Block.class);
        for (int id=256;id<8192;id++) slots.reserveSlot(id);
        marker = Highway.registerBlockOnly(Identifier.parse("worldgen_probe:marker"),Marker::new);
        var cargoId = Identifier.parse("worldgen_probe:cargo");
        cargo = Highway.registerBlockOnly(cargoId, Cargo::new);
        Highway.registerBlockEntityType(cargoId, CargoTile.class,
                net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(CargoTile::new, cargo));
        var sites = net.neoforged.neoforge.registries.DeferredRegister.create(
                net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE, "worldgen_probe");
        sites.register("station", () -> new PoiType(Set.of(BlockState.of(Block.blockGold, 0)), 1, 1));
        sites.register("marker", () -> new PoiType(Set.of(((BlockStateAccess)(Object)marker)
                .defaultBlockState().setValue(Marker.ACTIVE, true)), 2, 1));
        sites.register(org.moddedmite.fishloader.api.event.ModEvents.container("worldgen_probe").getEventBus());
        Highway.registerTerrainPass(Identifier.parse("worldgen_probe:terrain"),(world,terrain) -> {
            if (world.provider instanceof Dimensions.Provider p && p.key.equals(NOISE)
                    && terrain.chunkX()==50 && terrain.chunkZ()==77) {
                for (int x=0;x<16;x++) for (int z=0;z<16;z++) terrain.set(x,127,z,BlockState.of(Block.grass,0));
            }
            if (world.provider instanceof Dimensions.Provider p && p.key.equals(KEY)
                    && terrain.chunkX()==-30 && terrain.chunkZ()==41) {
                terrainCalls++;
                check(terrain.get(3,-64,4).getBlock()==Block.stone,"terrain pass order");
                terrain.set(9,319,8,BlockState.of(Block.stone,0));
            }
        });
        Dimensions.register(save -> Map.of(KEY,new ChunkGeneratorFactory(
                new DimensionManifest.Layout(RANGE,RANGE,384,true,false,64,"probe:test",1,1,"1".repeat(64)),
                seed -> {
                    check(seed==196,"seed "+seed);
                    return new Source();
                }, Map.of(BIOME,BiomeGenBase.plains), states()),NOISE,noise()));
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.LeftClickBlock.class,event -> {
            if (event.getAction() != Action.START) return;
            if (event.getPos().getX()==-315 && event.getPos().getY()==-1 && event.getPos().getZ()==661) {
                digEvents++;
                event.setCanceled(true);
            }
            if (event.getPos().getX()==-480 && event.getPos().getY()==255 && event.getPos().getZ()==656) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class,event -> {
            if (event.getHitVec().block_hit_y==-1) useEvents++;
        });
        if ("live".equals(PASS)) {
            if (Boolean.getBoolean("probe.client")) LiveClient.install();
            else LiveServer.install(KEY,NOISE);
            return;
        }
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,event -> {
            try {
                MobEffectHostTest.verify(event.getServer().worldServerForDimension(0));
                for (int id : Dimensions.layout().ids()) {
                    var world=event.getServer().worldServerForDimension(id);
                    if (Dimensions.layout().keys().get(id).equals(KEY)) verify(world);
                    else verifyNoise(world);
                }
                OverworldBiomeTest.verify(event.getServer().worldServerForDimension(0));
                verifyTransactions(event.getServer().worldServerForDimension(0));
                verifyBlockHooks(event.getServer().worldServerForDimension(0));
                verifyOrdinarySites(event.getServer().worldServerForDimension(0));
                EventHostTest.verify(event.getServer().worldServerForDimension(0));
                verifyAdvancements(event.getServer().worldServerForDimension(-2));
                Files.createFile(Path.of(PASS+".passed"));
            } catch (Throwable failure) {
                failure.printStackTrace();
            } finally {
                event.getServer().initiateShutdown();
            }
        });
    }

    /** Keep the real configuration registry, frames, codecs and tasks. Only replace the socket. */
    private static final class Endpoint extends NetHandler implements WorldgenChunkData.Listener, WorldgenChunkData.Cache {
        int cx = -30;
        Chunk published;
        int commits;
        public boolean isServerHandler() { return false; }
        public INetworkManager getNetManager() { return network; }
        final WorldgenChunkData.ClientColumns columns = new WorldgenChunkData.ClientColumns();
        public WorldgenChunkData.Cache highway$cache(World world) { return columns.bind(this); }
        public void highway$clearColumns() { columns.clear(); }
        public Chunk highway$current(int x,int z) { return published; }
        public void highway$publish(int x,int z,Chunk snapshot) {
            check(x==cx && z==41,"unexpected subscription "+x+","+z);
            published = snapshot;
            commits++;
        }
        final Queue<byte[]> frames = new ArrayDeque<>();
        final INetworkManager network = (INetworkManager)java.lang.reflect.Proxy.newProxyInstance(
                Endpoint.class.getClassLoader(),new Class<?>[]{INetworkManager.class,PayloadSession.Access.class,
                        org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender.class},
                this::invoke);
        final PayloadSession session = new PayloadSession(network);

        private Object invoke(Object proxy,java.lang.reflect.Method method,Object[] args) {
            return switch (method.getName()) {
                case "highway$payloads" -> session;
                case "highway$sendBuiltin" -> org.moddedmite.fishloader.builtin.highway.game.network.BuiltinPayload.send(session, (String)args[0], (byte[])args[1]);
                case "addToSendQueue" -> {
                    if (!(args[0] instanceof Packet250CustomPayload packet)) {
                        check(!(args[0] instanceof Packet51MapChunk || args[0] instanceof Packet52MultiBlockChange
                                || args[0] instanceof Packet53BlockChange || args[0] instanceof Packet56MapChunks
                                || args[0] instanceof Packet130UpdateSign || args[0] instanceof Packet132TileEntityData
                                || args[0] instanceof Packet97MultiBlockChange),"legacy terrain packet");
                        yield null; // Host inventory, animation and sound packets have separate handlers.
                    }
                    check(PayloadSession.CHANNEL.equals(packet.channel),"configuration channel");
                    frames.add(packet.data);
                    yield null;
                }
                case "setNetHandler" -> null;
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy==args[0];
                case "toString" -> "worldgen loopback";
                default -> throw new AssertionError(method);
            };
        }
    }

    private static WorldgenLayout negotiate() throws Exception {
        var server = new Endpoint();
        var client = new Endpoint();
        try { return negotiate(server,client); }
        finally {
            client.session.close();
            server.session.close();
            check(client.session.worldgenLayout()==null && server.session.worldgenLayout()==null,"layout leak");
        }
    }

    private static WorldgenLayout negotiate(Endpoint server,Endpoint client) throws Exception {
        java.util.function.Consumer<String> reject = reason -> { throw new AssertionError(reason); };
        for (int i=0;i<64;i++) {
            if (server.session.begin(true)) {
                client.session.activate();
                var received = client.session.worldgenLayout();
                check(received!=null && received.equals(server.session.worldgenLayout()),"configuration mismatch");
                return received;
            }
            while (!server.frames.isEmpty())
                client.session.receive(server.frames.remove(),PacketFlow.CLIENTBOUND,null,reject);
            while (!client.frames.isEmpty()) server.session.loginFrame(client.frames.remove(),reject,null);
        }
        throw new AssertionError("configuration did not complete");
    }

    private static final class Observer implements AutoCloseable {
        final Endpoint server = new Endpoint(), client = new Endpoint();
        final ServerPlayer player;
        final WorldServer world;
        boolean watching;

        Observer(WorldServer world,String name) throws Exception { this(world,name,-30); }

        Observer(WorldServer world,String name,int cx) throws Exception {
            this.world = world;
            client.cx = cx;
            negotiate(server,client);
            player = new ServerPlayer(world.getMinecraftServer(),world,name,new ItemInWorldManager(world));
            new NetServerHandler(world.getMinecraftServer(),server.network,player);
            player.dimension = world.getDimensionId();
            player.setPosition(cx*16+5,140,661);
            server.session.switchDimension(player.dimension);
            pump();
            watch();
        }

        void watch() {
            world.getPlayerManager().addPlayer(player);
            watching = true;
        }

        void remove() {
            world.getPlayerManager().removePlayer(player);
            watching = false;
            pump();
            check(client.published==null,"missing DROP");
        }

        void pump() {
            java.util.function.Consumer<String> fail = reason -> { throw new AssertionError(reason); };
            for (int i=0;i<12;i++) {
                server.session.tick();
                while (!server.frames.isEmpty())
                    client.session.receive(server.frames.remove(),PacketFlow.CLIENTBOUND,player,fail,client);
                client.session.tick();
                while (!client.frames.isEmpty())
                    server.session.receive(client.frames.remove(),PacketFlow.SERVERBOUND,player,fail,player.playerNetServerHandler);
            }
        }

        byte[] holdFullAck() {
            int before = client.commits;
            server.session.streamChunks(player);
            player.loadedChunks.clear();
            for (int i=0;i<12;i++) {
                server.session.tick();
                while (!server.frames.isEmpty())
                    client.session.receive(server.frames.remove(),PacketFlow.CLIENTBOUND,player,
                            reason -> { throw new AssertionError(reason); },client);
                client.session.tick();
            }
            check(client.commits==before+1 && client.published!=null && client.frames.size()==1,"missing FULL ACK");
            check(!server.session.hasAppliedColumn(player.dimension,client.cx,41),"published before ACK");
            return client.frames.remove();
        }

        void receiveColumn() throws Exception {
            int before = client.commits;
            server.session.streamChunks(player);
            check(client.commits==before,"early publication");
            pump();
            check(client.commits==before+1 && client.published!=null,"missing column update");
            var entry = server.session.worldgenLayout().dimensions().get(player.dimension);
            check(Arrays.equals(WorldgenChunkData.encode(client.published,entry),
                    WorldgenChunkData.encode(Dimensions.getChunkNow(world,client.cx,41),entry)),"stream mismatch");
        }

        public void close() {
            if (watching) remove();
            server.session.close();
            client.session.close();
        }
    }

    private static void verifyCrafting(WorldServer world) throws Exception {
        var server = new Endpoint();
        var client = new Endpoint();
        long time = world.getTotalWorldTime();
        try {
            negotiate(server,client);
            var player = new ServerPlayer(world.getMinecraftServer(),world,"CraftHost",new ItemInWorldManager(world));
            new NetServerHandler(world.getMinecraftServer(),server.network,player);
            var menu = (MITEContainerCrafting)player.openContainer;
            var grid = menu.craft_matrix;
            grid.setInventorySlotContents(0,new ItemStack(Item.reed));
            menu.onUpdate();
            var plan = CraftingPlan.menu(menu);
            check(plan!=null && player.hasFoodEnergy(),"craft host recipe result="+menu.current_crafting_result
                    +" slot="+menu.getSlot(0).getStack()+" allowed="+((SlotCrafting)menu.getSlot(0)).canPlayerCraftItem(player)
                    +" energy="+player.hasFoodEnergy());
            var job = ((CraftingSession.Access)menu).highway$crafting();
            java.util.function.IntConsumer send = action -> {
                client.session.send(PacketFlow.SERVERBOUND,new CraftingSession.Message(menu.windowId,1,job.operation(),action,0,0));
                while (!client.frames.isEmpty()) server.session.receive(client.frames.remove(),PacketFlow.SERVERBOUND,player,
                        reason -> { throw new AssertionError(reason); },player.playerNetServerHandler);
            };
            send.accept(CraftingSession.START);
            check(job.operation()!=0,"craft operation start");
            send.accept(CraftingSession.FINISH);
            send.accept(CraftingSession.FINISH);
            for (int i=1;i<plan.period();i++) {
                world.setTotalWorldTime(time+i);
                menu.onUpdate();
            }
            check(plan.matches(grid),"early crafting completion");
            world.setTotalWorldTime(time+plan.period());
            menu.onUpdate();
            check(job.operation()==0 && !plan.matches(grid),"crafting completion");
        } finally {
            world.setTotalWorldTime(time);
            client.session.close();
            server.session.close();
        }
    }

    private static void verifyObservers(WorldServer world) throws Exception {
        verifyCrafting(world);
        try (var traveler = new Observer(world,"Traveler")) {
            var server = world.getMinecraftServer();
            var home = server.worldServerForDimension(0);
            var player = traveler.player;
            var online = server.getConfigurationManager().playerEntityList;
            var target = new PlayerTravel.Position(-.5,80,-.5);
            online.add(player);
            world.playerEntities.add(player);
            try {
                var task = PlayerTravel.teleportCommand(player,home,target,()->true);
                check(task.result().isEmpty(),"queue travel "+task.result());
                Dimensions.tick(server);
                check(PlayerTravel.held(home,ChunkCoordIntPair.chunkXZ2Int(0,0)),"missing travel lease");
                check(PlayerTravel.teleportCommand(player,home,target,()->true).result().orElseThrow()
                        == PlayerTravel.Result.BUSY,"duplicate travel");
                check(task.cancel(),"cancel travel");
                Dimensions.tick(server);
                check(task.result().orElseThrow()==PlayerTravel.Result.CANCELLED &&
                        !PlayerTravel.held(home,ChunkCoordIntPair.chunkXZ2Int(0,0)),"travel cleanup");
                boolean[] allowed = {true};
                var revoked = PlayerTravel.teleportCommand(player,home,target,()->allowed[0]);
                allowed[0]=false;
                for (int i=0;i<2400 && revoked.result().isEmpty();i++) Dimensions.tick(server);
                check(revoked.result().orElseThrow()==PlayerTravel.Result.DENIED &&
                        player.worldObj==world && world.playerEntities.contains(player),"travel permission recheck");
            } finally {
                online.remove(player);
                world.playerEntities.remove(player);
            }
        }
        try (var a = new Observer(world,"ObserverA"); var b = new Observer(world,"ObserverB")) {
            a.receiveColumn();
            b.receiveColumn();
            check(a.client.published!=b.client.published,"shared column");
            a.remove();
            var baseline = b.client.published;
            check(world.setBlock(-475,159,661,Block.stone.blockID,0,0),"observer change");
            world.getPlayerManager().markBlockForUpdate(-475,159,661);
            b.receiveColumn();
            check(b.client.published==baseline,"expected incremental state update");
            check(a.client.published==null,"late column");
            a.watch();
            a.receiveColumn();
            check(world.setBlock(-475,159,661,0,0,0),"observer restore");
            world.getPlayerManager().markBlockForUpdate(-475,159,661);
            a.receiveColumn();
            check(a.client.published.getBlockID(5,159,5)==0,"air replacement");
            a.remove();
            a.watch();
            a.receiveColumn();
            a.player.theItemInWorldManager.onBlockClicked(-480,255,656,EnumFace.TOP);
            a.receiveColumn();
            check(a.client.published.getBlockID(0,255,0)==Block.glowStone.blockID,"cancelled click rollback");

            // A slow client leaves the ninth column queued. Unloading one frees exactly one slot.
            a.remove();
            a.watch();
            var queue = a.player.loadedChunks;
            int total = queue.size();
            check(total>9,"insufficient watch radius");
            var first = (ChunkCoordIntPair)queue.getFirst();
            for (int i=0;i<12;i++) {
                a.server.session.streamChunks(a.player);
                a.server.session.tick();
            }
            check(queue.size()==total-8,"FULL window exceeded");
            a.server.session.dropChunk(a.player.dimension,first.chunkXPos,first.chunkZPos);
            a.server.session.streamChunks(a.player);
            a.server.session.streamChunks(a.player);
            check(queue.size()==total-9,"DROP did not free exactly one FULL slot");
            // Close without pumping the multi-column frames into the single-column fixture.
            world.getPlayerManager().removePlayer(a.player);
            a.watching = false;
        }
    }

    private static void verifyActions(Observer a,int x,int z) throws Exception {
        var player = a.player;
        int start = digEvents;
        a.client.session.dig(player,EnumSignal.digging_block_start,x,-1,z,EnumFace.TOP);
        a.pump();
        a.receiveColumn();
        check(digEvents==start,"accepted distant action");
        player.setPositionAndRotation(x+.5,0,z+.5,0,90);
        var hit = player.getSelectedObject(1,false,false,null);
        check(hit!=null && hit.isBlock() && hit.block_hit_y==-1 && hit.face_hit==EnumFace.TOP,"negative Y selection "+hit);
        player.capabilities.allowEdit=false;
        a.client.session.dig(player,EnumSignal.digging_block_start,x,-1,z,EnumFace.TOP);
        a.pump();
        a.receiveColumn();
        check(digEvents==start,"ignored edit permission");
        player.capabilities.allowEdit=true;
        a.client.session.dig(player,EnumSignal.digging_block_start,x,-1,z,EnumFace.TOP);
        a.client.frames.add(a.client.frames.element().clone());
        a.pump();
        a.receiveColumn();
        check(digEvents==start+1,"cancelled or duplicated dig "+digEvents);
        a.client.session.dig(player,EnumSignal.digging_block_complete,x,-1,z,null);
        a.pump();
        a.receiveColumn();
        check(a.world.getBlockId(x,-1,z)==Block.stone.blockID,"cancelled dig completed");
        int uses = useEvents;
        a.client.session.useBlock(player,hit,false);
        a.pump();
        a.receiveColumn();
        check(useEvents==uses+1,"use did not reach host");
        player.setPositionAndRotation(x+.5,1.05,z+.5,0,90);
        player.setHeldItemStack(new ItemStack(Block.dirt,2,0));
        var denyItem = new java.util.concurrent.atomic.AtomicBoolean(true);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, event -> {
            if (event.getEntity() == player && denyItem.getAndSet(false)) event.setUseItem(TriState.FALSE);
        });
        a.client.session.useBlock(player,hit,false);
        a.pump();
        a.receiveColumn();
        check(a.world.isAirBlock(x,0,z) && player.getHeldItemStack().stackSize==2, "denied item still placed");
        a.client.session.useBlock(player,hit,false);
        a.pump();
        a.receiveColumn();
        check(a.world.getBlockId(x,0,z)==Block.dirt.blockID && player.getHeldItemStack().stackSize==1,
                "placement across zero or held stack");
        player.setHeldItemStack(new ItemStack(Item.shovelIron,1,0));
        player.onGround = true;
        float speed = player.getDamageVsBlock(x,0,z,true);
        check(speed>0 && speed<1,"test dig speed "+speed);
        var actions = new ArrayList<Action>();
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.LeftClickBlock.class, event -> {
            if (event.getEntity() == player && event.getPos().equals(new BlockPos(x,0,z))) actions.add(event.getAction());
        });
        a.client.session.dig(player,EnumSignal.digging_block_start,x,0,z,EnumFace.TOP);
        a.client.session.dig(player,EnumSignal.digging_block_cancel,x,0,z,null);
        a.pump();
        a.receiveColumn();
        check(actions.equals(List.of(Action.START, Action.ABORT)), "abort " + actions);
        a.client.session.dig(player,EnumSignal.digging_block_start,x,0,z,EnumFace.TOP);
        a.client.session.dig(player,EnumSignal.digging_block_complete,x,0,z,null);
        a.pump();
        a.receiveColumn();
        check(a.world.getBlockId(x,0,z)==Block.dirt.blockID,"early harvest");
        long tick = a.world.getTotalWorldTime();
        try {
            a.client.session.dig(player,EnumSignal.digging_block_start,x,0,z,EnumFace.TOP);
            a.pump();
            a.world.setTotalWorldTime(tick+(long)Math.ceil(1.0/speed));
            a.client.session.dig(player,EnumSignal.digging_block_complete,x,0,z,null);
            a.pump();
            a.receiveColumn();
            check(actions.equals(List.of(Action.START,Action.ABORT,Action.START,Action.START,Action.STOP)),
                    "dig sequence " + actions);
            check(a.world.getBlockId(x,0,z)==0 && a.client.published.getBlockID(5,0,5)==0,"harvest across zero");
        } finally {
            a.world.setTotalWorldTime(tick);
        }
    }

    private static void verifyUpdates(WorldServer world) throws Exception {
        int cx=-20, x=cx*16+5, z=661;
        try (var a = new Observer(world,"DeltaProbe",cx); var peer = new Observer(world,"DeltaPeer",cx)) {
            check(world.setBlock(x+1,-1,z,Block.signPost.blockID,0,0),"sign placement");
            var sign = (TileEntitySign)world.getBlockTileEntity(x+1,-1,z);
            sign.signText[0] = "负高度";
            var firstAck = a.holdFullAck();
            var attempts = new java.util.concurrent.atomic.AtomicInteger();
            var menu = new net.minecraft.world.SimpleMenuProvider((id,inventory,viewer) -> {
                attempts.incrementAndGet();
                return null;
            },"FULL barrier");
            org.moddedmite.fishloader.builtin.highway.game.network.MenuSync.open(a.player,menu);
            check(attempts.get()==0,"menu opened before FULL ACK");
            peer.receiveColumn();
            peer.player.loadedChunks.clear();
            // Limit this fixture to the centre column while continuing to use the real PlayerManager watch.
            a.player.loadedChunks.clear();
            var baseline = a.client.published;
            var data = org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.of(
                    Dimensions.getChunkNow(world,cx,41));
            var first = (TileEntitySign)baseline.getChunkBlockTileEntity(6,-1,5);
            check(first!=sign && "负高度".equals(first.signText[0]) && !first.isEditable(),"sign FULL");
            sign.signText[0] = "updated";
            world.getPlayerManager().markBlockForUpdate(x+1,-1,z);
            a.server.session.streamChunks(a.player);
            a.pump();
            check(a.client.commits==1 && "负高度".equals(first.signText[0]),"delta overtook FULL ACK");
            a.client.frames.add(firstAck);
            a.client.frames.add(firstAck);
            a.pump();
            check(a.server.session.hasAppliedColumn(a.player.dimension,cx,41),"ACK not accepted");
            org.moddedmite.fishloader.builtin.highway.game.network.MenuSync.open(a.player,menu);
            check(attempts.get()==1,"menu factory blocked after FULL ACK");
            a.receiveColumn();
            peer.receiveColumn();
            var second = (TileEntitySign)baseline.getChunkBlockTileEntity(6,-1,5);
            check(first.isInvalid() && "updated".equals(second.signText[0]),"sign DELTA");
            check(world.setBlock(x+1,-1,z,0,0,0),"sign removal");
            world.getPlayerManager().markBlockForUpdate(x+1,-1,z);
            a.receiveColumn();
            peer.receiveColumn();
            check(second.isInvalid() && baseline.chunkTileEntityMap.isEmpty(),"stale sign");
            for (int count : new int[]{63,64,65}) {
                for (int i=0;i<count;i++) {
                    int y = i==0 ? -1 : i==1 ? 255 : i==2 ? 319 : i-67;
                    var state = count==64 ? BlockState.AIR : BlockState.of(i==1 ? Block.glowStone : Block.stone,0);
                    data.set(x&15,y,z&15,state);
                    world.getPlayerManager().markBlockForUpdate(x,y,z);
                }
                data.relight();
                a.receiveColumn();
                peer.receiveColumn();
                check(a.client.published==baseline,"unexpected full refresh");
            }
            check(baseline.getBlockID(5,-1,5)==Block.stone.blockID
                    && baseline.getBlockID(5,255,5)==Block.glowStone.blockID,"vertical alias");
            baseline.getBiomeArray()[0]=(byte)255;
            a.server.session.changedBiomes(a.player.dimension,cx,41);
            a.receiveColumn();
            check(a.client.published==baseline,"expected biome replacement");
            baseline.storageArrays[0].setExtBlocklightValue(0,0,0,15);
            a.server.session.changedBlock(a.player.dimension,cx*16-1,-64,z);
            a.receiveColumn();
            check(a.client.published==baseline,"expected light replacement");

            verifySpecialItems(a);
            verifyActions(a,x,z);
            peer.receiveColumn();
            check(peer.client.published.getBlockID(5,0,5)==0,"second observer stale placement");
            int commits = a.client.commits;
            check(world.setBlock(x,-1,z,0,0,0),"missed change");
            world.getPlayerManager().markBlockForUpdate(x,-1,z);
            a.server.session.streamChunks(a.player);
            for (int i=0;i<12;i++) a.server.session.tick();
            check(!a.server.frames.isEmpty(),"missing frame to drop");
            a.server.frames.clear();
            world.getPlayerManager().markBlockForUpdate(x,255,z);
            a.server.session.streamChunks(a.player);
            a.pump();
            check(a.client.commits==commits && baseline.getBlockID(5,-1,5)==Block.stone.blockID,"gap committed");
            peer.receiveColumn();
            check(peer.client.published.getBlockID(5,-1,5)==0,"gap affected other observer");
            a.receiveColumn();
            check(a.client.published!=baseline && a.client.published.getBlockID(5,-1,5)==0,"resync failed");
            a.client.published=null;
            a.server.session.changedBiomes(a.player.dimension,cx,41);
            a.server.session.streamChunks(a.player);
            a.pump();
            check(a.client.published==null,"missing baseline was patched");
            a.receiveColumn();
            var other = peer.client.published;
            int published = a.client.commits;
            int original = a.player.dimension;
            a.player.dimension = 0;
            a.server.session.switchDimension(0);
            a.pump();
            check(a.client.published==null && a.client.commits==published+1 && peer.client.published==other,"switch isolation");
            a.player.dimension = original;
            a.server.session.switchDimension(original);
            a.pump();
            a.player.loadedChunks.add(new ChunkCoordIntPair(cx,41));
            var nextAck = a.holdFullAck();
            a.client.frames.add(firstAck);
            a.pump();
            check(!a.server.session.hasAppliedColumn(original,cx,41),"stale ACK crossed epoch");
            a.client.frames.add(nextAck);
            a.pump();
            check(a.server.session.hasAppliedColumn(original,cx,41),"new epoch ACK not accepted");
        }
    }

    private static void verifySnapshot(WorldServer world,Chunk chunk) throws Exception {
        var entry = WorldgenLayout.snapshot().dimensions().get(world.getDimensionId());
        byte[] bytes = WorldgenChunkData.encode(chunk,entry);
        int x=chunk.xPosition, z=chunk.zPosition;
        var copy = WorldgenChunkData.decode(world,x,z,entry,bytes);
        check(copy!=chunk && Arrays.equals(bytes,WorldgenChunkData.encode(copy,entry)),"FULL terrain snapshot");
        for (Object value : copy.chunkTileEntityMap.values()) {
            if (value instanceof TileEntityChest chest) check(chest.getStackInSlot(0)==null,"private inventory leaked");
        }
        check(copy.chunkTileEntityMap.size()==chunk.chunkTileEntityMap.size(),"missing display entity");
        byte[] badPalette = bytes.clone(), badDisplay = bytes.clone();
        badPalette[36]++;
        // Fixture columns end in a chest position, or the zero display count.
        java.nio.ByteBuffer.wrap(badDisplay).putInt(bytes.length-4,Integer.MAX_VALUE);
        for (var invalid : List.of(Arrays.copyOf(bytes,bytes.length-1),Arrays.copyOf(bytes,bytes.length+1),badPalette,badDisplay)) {
            try {
                WorldgenChunkData.decode(world,x,z,entry,invalid);
                throw new AssertionError("accepted invalid terrain snapshot");
            } catch (java.io.IOException expected) {
                check(Dimensions.getChunkNow(world,x,z)==chunk,"partial terrain publication");
            }
        }
    }

    private static void awaitReady(TerrainPrefetch pool) {
        long deadline = System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
        while (pool.stats().ready()==0) {
            if (System.nanoTime()-deadline>=0) throw new AssertionError("terrain timeout "+pool.stats());
            java.util.concurrent.locks.LockSupport.parkNanos(100_000);
        }
    }

    private void verifyFrontier(WorldServer world,TerrainPrefetch pool) throws Exception {
        var server = world.getMinecraftServer();
        var manager = server.getConfigurationManager();
        var players = manager.playerEntityList;
        var player = new ServerPlayer(server,world,"Frontier",new ItemInWorldManager(world));
        player.dimension = world.getDimensionId();
        int cx = -180, cz = 120, target = cx-manager.getViewDistance()-1;
        player.setPosition(cx*16+1,140,cz*16+1);
        var before = pool.stats();
        players.add(player);
        try {
            Dimensions.tick(server);
            check(pool.stats().subscriptions()==0,"stationary prefetch");
            player.setPosition(cx*16+0.5,140,cz*16+1);
            Dimensions.tick(server);
            awaitReady(pool);
            check(Dimensions.getChunkNow(world,target,cz)==null,"frontier forced load");
            world.getChunkFromChunkCoords(target,cz);
            check(pool.stats().claimed()==before.claimed()+1,"wrong negative frontier "+pool.stats());
            player.setPosition(cx*16+0.5,140,cz*16+2);
            Dimensions.tick(server);
            check(pool.stats().subscriptions()==1,"no south frontier");
        } finally {
            players.remove(player);
            Dimensions.tick(server);
        }
        check(pool.stats().subscriptions()==0,"player exit retained frontier");
    }

    private void verifyNoise(WorldServer world) throws Exception {
        var pool = Dimensions.prefetch().orElse(null);
        check((pool!=null)==Boolean.getBoolean("fish.highway.terrainPrefetch"),"prefetch option");
        if (pool!=null) {
            check(pool.stats().slots()==0,"stale work at startup");
            pool.request(world,-30,41).orElseThrow();
            awaitReady(pool);
            check(Dimensions.getChunkNow(world,-30,41)==null,"prefetch published terrain");
            if (PASS.equals("reopen")) {
                verifyDamage(world);
                check(pool.stats().slots()==0 && pool.stats().claimed()==0,"corrupt record used terrain");
                pool.request(world,-30,41).orElseThrow();
                awaitReady(pool);
            }
        }
        world.getChunkFromChunkCoords(-30,41);
        if (pool!=null) {
            var stats = pool.stats();
            check(stats.slots()==0 && stats.reservedBytes()==0,"unreleased result "+stats);
            if (PASS.equals("create")) {
                check(stats.claimed()==1,"ready result missed "+stats);
                for (int i=0;i<6 && pool.stats().runningTakeovers()==0;i++) {
                    int cx = -100-i*4;
                    pool.request(world,cx,80).orElseThrow();
                    long deadline = System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
                    while (pool.stats().running()==0 && pool.stats().ready()==0)
                        if (System.nanoTime()-deadline>=0) throw new AssertionError("worker did not start");
                    world.getChunkFromChunkCoords(cx,80);
                    check(world.getBlockId(cx*16,127,80*16)==Block.stone.blockID,"takeover result");
                }
                check(pool.stats().runningTakeovers()>0,"no running takeover "+pool.stats());
            } else {
                check(stats.claimed()==0 && stats.cancelled()==2,"disk result lost "+stats);
            }
            if (PASS.equals("create")) verifyFrontier(world,pool);
            long deadline = System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
            while (pool.stats().slots()!=0 && System.nanoTime()-deadline<0)
                java.util.concurrent.locks.LockSupport.parkNanos(100_000);
            check(pool.stats().reservedBytes()==0,"leaked terrain reservation");
            Files.writeString(Path.of(PASS+".prefetch"),pool.stats()+System.lineSeparator());
        }
        // Seed 196 rolls a creature group in (50,77). Only this fixture has a grass surface.
        world.getChunkFromChunkCoords(50,77);
        var animals = new TreeSet<UUID>();
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof EntityAnimal mob && Math.floor(mob.posX/16)==50 && Math.floor(mob.posZ/16)==77)
                animals.add(mob.getUniqueID());
        }
        check(!animals.isEmpty(),"missing original animals");
        var savedAnimals = Path.of("original-animals.txt");
        if (PASS.equals("create")) Files.writeString(savedAnimals, animals.toString());
        else check(Files.readString(savedAnimals).equals(animals.toString()),"original animals regenerated");
        int x=-480,z=656;
        check(!world.hasSkylight() && world.provider.hasNoSky && world.getSavedSkylightValue(x,255,z)==0,"no sky");
        check(world.getBlockId(x,127,z)==Block.stone.blockID,"noise top");
        for (int y=128;y<255;y++) check(world.getBlockId(x,y,z)==0,"noise air "+y);
        if (PASS.equals("create")) check(world.setBlock(x,255,z,Block.glowStone.blockID,0,0),"high light");
        check(world.getSavedBlocklightValue(x,254,z)==14,"block light");
        verifySnapshot(world,world.getChunkFromChunkCoords(-30,41));
        verifyObservers(world);
        world.saveAllChunks(true,null);
    }

    private static NBTTagCompound itemTag;

    private void verifyOrdinarySites(WorldServer world) {
        var pos = new BlockPos(-474, 180, 660);
        var chunk = world.getChunkFromBlockCoords(pos.getX(), pos.getZ());
        var sites = PoiManager.of(world);
        if (PASS.equals("create")) {
            var active = ((BlockStateAccess)(Object)marker).defaultBlockState().setValue(Marker.ACTIVE, true);
            check(((WorldBlockStateAccess)(Object)world).setBlock(pos, active, 0), "ordinary marker");
            check(sites.take(t -> true, (type, p) -> true, pos, 0).isPresent(), "ordinary POI");
            var adjacent = new BlockPos(pos.getX() + 1, pos.getY(), pos.getZ());
            var access = (WorldBlockStateAccess)(Object)world;
            check(access.setBlock(adjacent, active, 0), "adjacent marker");
            var tag = new NBTTagCompound();
            PoiSectionStorage.write(chunk, tag);
            String section = Integer.toString(pos.getY() >> 4);
            String key = Short.toString(SectionPos.sectionRelativePos(adjacent));
            tag.getCompoundTag("fish:poi").getCompoundTag(section).getCompoundTag(key).setString("type", "BAD ID");
            PoiSectionStorage.read(chunk, tag);
            check(sites.getType(adjacent).isEmpty() && sites.getType(pos).isPresent(), "isolate invalid POI");
            var retained = new NBTTagCompound();
            PoiSectionStorage.write(chunk, retained);
            check(retained.getCompoundTag("fish:poi").getCompoundTag(section).getCompoundTag(key)
                    .getString("type").equals("BAD ID"), "retain invalid POI");
            check(access.setBlock(adjacent, active.setValue(Marker.ACTIVE, false), 0)
                    && access.setBlock(adjacent, active, 0) && sites.getType(adjacent).isPresent(), "repair POI");
        } else {
            check(sites.getCountInRange(t -> true, pos, 0, PoiManager.Occupancy.IS_OCCUPIED) == 1, "ordinary POI saved");
            check(sites.release(pos) && !sites.release(pos), "ordinary ticket bound");
        }
    }

    private void verify(WorldServer world) throws Exception {
        var table = WorldgenLayout.snapshot();
        var decoded = negotiate();
        check(table.equals(decoded) && table.dimensions().size()==2,"layout dictionary");
        var loginBytes = new java.io.ByteArrayOutputStream();
        DimensionLogin.snapshot().write(new java.io.DataOutputStream(loginBytes));
        var login = DimensionLogin.read(new java.io.DataInputStream(
                new java.io.ByteArrayInputStream(loginBytes.toByteArray()))).bind(decoded);
        for (var entry : decoded.dimensions().entrySet()) {
            var provider = (Dimensions.Provider)login.provider(entry.getKey());
            check(provider.hasNoSky!=entry.getValue().layout().hasSkyLight() && provider.layout.equals(entry.getValue().layout()),"client provider geometry");
        }
        itemTag = new NBTTagCompound();
        check(new EntityItem(world,-464.5,0.5,660.5,new ItemStack(Block.stone,1,0))
                .writeToNBTOptional(itemTag),"item tag");
        verifyRecovery(world);
        check(Dimensions.getChunkNow(world,-30,41)==null,"unexpected load");
        if (PASS.equals("reopen")) verifyDamage(world);
        var found = world.getChunkProvider().findClosestStructure(world,"test:span",-450,0,660);
        check(found!=null && found.x==-465 && found.y==-1,"locate");
        check(Dimensions.getChunkNow(world,-30,41)==null,"locate loaded target");
        var chunk = world.getChunkFromChunkCoords(-30,41);
        verifySpan(world,chunk);
        BrainHostTest.verify(world);
        verifySnapshot(world,chunk);
        var entries = ((StructureIndex.Holder)(Object)chunk).highway$structures().entries();
        check(entries.size()==1 && entries.getFirst().bounds().y0()==-64,"structure");
        check(chunk.getBlockStorageArray().length==24,"section count");
        int x=-477,z=660;
        check(Dimensions.getBiome(world,x,-64,z).orElseThrow().equals(BIOME),"biome");
        for (int i=0;i<MARKERS.length;i++) {
            int y=MARKERS[i];
            if (PASS.equals("create")) {
                check(world.getBlockId(x,y,z)==states().get(i+1).getBlock().blockID,"generated "+y);
                check(world.setBlock(x,y,z,Block.dirt.blockID,0,0),"write "+y);
            }
            check(world.getBlockId(x,y,z)==Block.dirt.blockID,"saved "+y);
        }
        check(world.hasSkylight() && chunk.hasSkylight(),"sky flag");
        check(chunk.getAreLevelsEmpty(-80,-65) && chunk.getAreLevelsEmpty(320,335),"outside render bounds");
        check(!chunk.getAreLevelsEmpty(-65,-64) && !chunk.getAreLevelsEmpty(303,304),"mesh border");
        for (int y : new int[]{-64,319}) {
            var cache = new ChunkCache(world,x,y,z,x,y,z,1);
            check(cache.getHeight()==384 && !cache.extendedLevelsInChunkCache(),"invisible section "+y);
            check(cache.getBlockId(x,y,z)==Block.dirt.blockID,"render state "+y);
            check(world.setBlock(x+1,y,z,Block.glowStone.blockID,0,0),"render lamp "+y);
            check(cache.getSpecialBlockBrightness(EnumSkyBlock.Block,x+1,y,z)==15,"special light "+y);
            check((cache.getLightBrightnessForSkyBlocks(x+1,y,z,0)&240)==240,"packed light "+y);
            check(cache.getLightBrightness(x+1,y,z)==world.provider.lightBrightnessTable[15],"combined light "+y);
            check(world.setBlock(x+1,y,z,0,0,0),"remove render lamp "+y);
        }
        var edge = new ChunkCache(world,x,-64,z,x,319,z,1);
        for (int y : new int[]{-64,-1,256,319}) {
            var pos = new BlockPos(x+1,y,z);
            check(world.blockExists(x+1,y,z) && world.checkChunksExist(x+1,y,z,x+1,y,z), "loaded height "+y);
            check(world.setBlock(x+1,y,z,Block.waterStill.blockID,0,0), "water "+y);
            check(FluidState.read(world,pos).is(Fluids.WATER) && FluidState.read(edge,pos).is(Fluids.WATER), "fluid "+y);
            if (y == 256) {
                var probe = new EntityZombie(world) {
                    int moves, calls;
                    boolean takeOver = true;
                    @Override public boolean isInWater() { return true; }
                    @Override public void moveEntity(double dx,double dy,double dz) { moves++; }
                    public boolean moveInFluid(net.neoforged.neoforge.common.extensions.ILivingEntityExtension.FluidMovement input) {
                        calls++;
                        check(input.fluid()==Fluids.WATER && input.position().equals(pos) && input.depth()>0
                                && input.strafe()==.25f && input.forward()==.5f, "fluid movement context");
                        if (takeOver) moveEntity(.1,0,0);
                        return takeOver;
                    }
                };
                probe.setPosition(x+1.5,y,z+.5);
                check(Fluids.WATER.is(net.minecraft.tags.FluidTags.SWIMMABLE)
                        && !Fluids.LAVA.is(net.minecraft.tags.FluidTags.SWIMMABLE), "swimmable defaults");
                probe.moveEntityWithHeading(.25f,.5f);
                check(probe.calls==1 && probe.moves==1,"fluid movement takeover");
                probe.takeOver=false;
                probe.moveEntityWithHeading(.25f,.5f);
                check(probe.calls==2 && probe.moves==2,"fluid movement fallback");
            }
            check(world.setBlock(x+1,y,z,0,0,0), "remove water "+y);
        }
        for (int y : new int[]{-65,320}) check(!world.blockExists(x,y,z),"outside height "+y);
        var horse = new EntityHorse(world);
        var horseChest = Capabilities.Item.ENTITY.getCapability(horse,null);
        var mob = new EntityZombie(world);
        var gear = Capabilities.Item.ENTITY.getCapability(mob,null);
        var stick = ItemResource.of(Item.stick);
        check(horseChest.isValid(0,ItemResource.of(Item.saddle)) && !horseChest.isValid(0,stick),"horse inventory");
        check(gear.size()==5 && Capabilities.Item.ENTITY_AUTOMATION.getCapability(mob,null)==null,"mob inventory");
        try (var tx = Transaction.openRoot()) {
            check(gear.insert(0,stick,1,tx)==1 && stick.matches(mob.getHeldItemStack()),"mob hand");
        }
        check(mob.getHeldItemStack()==null,"mob rollback");
        check(edge.getSkyBlockTypeBrightness(EnumSkyBlock.Sky,x+1,-65,z)==0,"light below floor");
        check(edge.getSkyBlockTypeBrightness(EnumSkyBlock.Sky,x,320,z)==15,"sky above ceiling");
        check(world.getBlockTileEntity(x,-1,z)==null && world.getBlockTileEntity(x,0,z)==null,"empty tile lookup");
        check(!world.setBlockMetadataWithNotify(x,-65,z,1,0),"out-of-range metadata");
        check(world.getHeightValue(x,z)==320 && world.getHeightValue(x+1,z)==-64,"height map");
        check(world.getSavedSkylightValue(x+1,-64,z)==15 && world.getSavedSkylightValue(x,319,z)==0,"sky column");
        for (int y : new int[]{-65,320}) check(!world.setBlock(x,y,z,Block.dirt.blockID,0,0),"bounds "+y);
        for (int y : new int[]{-1,255}) {
            check(world.setBlock(x-3,y,z,Block.glowStone.blockID,0,0),"lamp");
            check(world.getFullBlockLightValue(x-3,y,z)==15 && world.getBlockLightValue(x-3,y,z)==15,"full light");
            world.getChunkFromChunkCoords(-31,41);
            check(world.getSavedBlocklightValue(x-4,y+1,z)==13,"edge "+y);
            check(world.setBlock(x-3,y,z,0,0,0),"remove");
            check(world.getSavedBlocklightValue(x-4,y+1,z)==0,"dark "+y);
        }
        if (PASS.equals("create")) {
            check(world.setBlock(x+2,-1,z,Block.chest.blockID,2,0),"chest");
            var chest = (TileEntityChest)world.getBlockTileEntity(x+2,-1,z);
            chest.setInventorySlotContents(0,new ItemStack(Block.stone,3,0));
        }
        var chest = (TileEntityChest)world.getBlockTileEntity(x+2,-1,z);
        check(chest.getStackInSlot(0).stackSize==3,"chest contents");
        var access = (WorldBlockStateAccess)(Object)world;
        var pos = new BlockPos(x+3,256,z);
        var active = ((BlockStateAccess)(Object)marker).defaultBlockState().setValue(Marker.ACTIVE,true);
        check(marker.blockID>4095,"narrow id "+marker.blockID);
        if (PASS.equals("create")) check(access.setBlock(pos,active,0),"wide write");
        check(access.getBlockState(pos).equals(active),"wide state");
        var sites = PoiManager.of(world);
        check(sites.findClosest(t -> true, pos, 0, PoiManager.Occupancy.ANY).orElseThrow().equals(pos), "POI lookup");
        if (PASS.equals("create")) {
            check(sites.take(t -> true, (t,p) -> true, pos, 0).isPresent(), "first ticket");
        } else {
            check(sites.getCountInRange(t -> true, pos, 0, PoiManager.Occupancy.IS_OCCUPIED) == 1, "POI saved");
        }
        check(sites.take(t -> true, (t,p) -> true, pos, 0).isPresent(), "second ticket");
        check(sites.take(t -> true, (t,p) -> true, pos, 0).isEmpty(), "POI overflow");
        check(sites.release(pos), "POI release");
        if (PASS.equals("reopen")) {
            check(access.setBlock(pos, active.setValue(Marker.ACTIVE, false), 0) && sites.getType(pos).isEmpty(), "POI removal");
            check(access.setBlock(pos, active, 0) && sites.getType(pos).isPresent(), "POI replacement");
        }
        var entity = new EntityItem(world);
        entity.setPosition(x+1,-1,z);
        chunk.addEntity(entity);
        for (int y : new int[]{-1,0,255,256}) {
            entity.setPosition(x+1,y,z);
            world.updateEntityWithOptionalForce(entity,false);
            var lists = chunk.getEntityListsForReadingOnly();
            check(lists[RANGE.sectionIndex(y)].contains(entity),"bucket "+y);
            check(Arrays.stream(lists).filter(list -> list.contains(entity)).count()==1,"duplicate");
            check(world.getEntitiesWithinAABB(EntityItem.class,entity.boundingBox).contains(entity),"query "+y);
        }
        chunk.removeEntity(entity);
        for (int y : new int[]{-1,256}) {
            var pool = world.getWorldVec3Pool();
            check(world.getBlockCollisionForPhysicalReach(pool.getVecFromPool(x+.5,y+.5,z-2),
                    pool.getVecFromPool(x+.5,y+.5,z+.5))!=null,"ray "+y);
            entity.setPosition(x+.5,y+.25,z+.5);
            check(!world.getCollidingBlockBounds(entity.boundingBox,entity).isEmpty(),"collision "+y);
        }
        startPiston(world, chunk);
        world.saveAllChunks(true,null);
        world.theChunkProviderServer.unloadChunksIfNotNearSpawn(-30,41);
        world.theChunkProviderServer.unloadQueuedChunks();
        check(Dimensions.getChunkNow(world,-30,41)==null,"unload");
        var neighbor = world.getChunkFromChunkCoords(-29,41);
        check(world.getBlockId(-464,-1,660)==Block.stone.blockID,"span neighbor");
        var located = world.getChunkProvider().findClosestStructure(world,"test:span",-464,0,660);
        check(located!=null && located.x==-465,"stored start");
        check(Dimensions.getChunkNow(world,-30,41)==null,"neighbor forced load");
        world.getChunkFromChunkCoords(-30,41);
        verifySpan(world,world.getChunkFromChunkCoords(-30,41));
        finishPiston(world);
        check(access.getBlockState(pos).equals(active),"wide state after unload");
        check(world.getBlockId(-471,319,664)==Block.stone.blockID,"terrain edit");
        check(terrainCalls==(PASS.equals("create") ? 1 : 0),"unexpected terrain calls "+terrainCalls);
        verifyUpdates(world);
        world.saveAllChunks(true,null);
    }

    private void verifyDamage(WorldServer world) throws Exception {
        // Corrupt a disposable test record, then restore the bytes for the normal reopen test.
        var region = Dimensions.layout().directory(KEY).resolve("region/r.-1.1.mca");
        byte[] good = Files.readAllBytes(region), damaged = good.clone();
        int sector = java.nio.ByteBuffer.wrap(good).getInt(4*(2+9*32))>>>8;
        damaged[sector*4096+5] ^= 1;
        try {
            Files.write(region,damaged);
            try {
                world.getChunkFromChunkCoords(-30,41);
                throw new AssertionError("accepted corrupt chunk");
            } catch (IllegalStateException expected) {
                check(expected.getMessage().contains("Cannot load chunk"),"wrong failure "+expected);
            }
            check(Dimensions.getChunkNow(world,-30,41)==null,"published corrupt chunk");
            check(Arrays.equals(damaged,Files.readAllBytes(region)),"rewrote corruption");
        } finally {
            Files.write(region,good);
        }
    }

    // Each checkpoint owns a distinct region. Reopen a copy of its bytes in the next server JVM.
    private void verifyRecovery(WorldServer world) throws Exception {
        for (int phase=0;phase<3;phase++) {
            int cx=96+32*phase, cz=91;
            var region = Dimensions.layout().directory(KEY).resolve("region/r."+(cx>>5)+".2.mca");
            var snapshot = Path.of("checkpoint-"+phase+".mca");
            if (PASS.equals("create")) {
                var chunk = world.getChunkFromChunkCoords(cx,cz);
                if (phase>0) {
                    var pending = world.getPendingBlockUpdates(chunk,true);
                    check(pending!=null && pending.size()==1,"consume pending");
                    world.setBlock(cx*16+8,-1,cz*16+8,Block.dirt.blockID,0,0);
                    if (phase==2) world.saveAllChunks(true,null);
                }
                Files.copy(region,snapshot);
            } else {
                Files.copy(snapshot,region,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                var chunk = world.getChunkFromChunkCoords(cx,cz);
                var pending = world.getPendingBlockUpdates(chunk,false);
                check((pending==null ? 0 : pending.size())==(phase==2 ? 0 : 1),"checkpoint tick "+phase);
                check(chunk.getBlockID(8,-1,8)==(phase==2 ? Block.dirt : Block.stone).blockID,"checkpoint state "+phase);
            }
        }
    }

    private void verifySpan(WorldServer world,Chunk chunk) {
        check(world.getBlockMetadata(-465,-1,660)==2,"structure chest facing");
        var chest = (TileEntityChest)world.getBlockTileEntity(-465,-1,660);
        check(chest!=null && chest.getStackInSlot(0).stackSize==2,"generated chest");
        long items = 0;
        for (var bucket : chunk.getEntityListsForReadingOnly())
            for (Object value : bucket) if (value instanceof EntityItem) items++;
        check(items==1,"generated entity count "+items);
        var pending = (List<?>)world.getPendingBlockUpdates(chunk,false);
        check(pending!=null && pending.stream().map(NextTickListEntry.class::cast)
                .filter(e -> e.yCoord==-1 && (e.xCoord==-468 || e.xCoord==-467)).count()==2,"generated ticks "+pending);
    }

    private static final class Source implements ChunkGenerator<BlockState,Identifier,NBTTagCompound> {
        public HeightRange getHeightAccessor() { return RANGE; }
        public HeightRange getHeightAccessorForGeneration() { return RANGE; }
        public Set<Identifier> possibleBiomes() { return Set.of(BIOME); }
        public Identifier getNoiseBiome(int x,int y,int z) { return BIOME; }
        public List<StructureStartData> createStructures(int x,int z) {
            if (x!=-30 || z!=41) return List.of();
            var box = new StructureIndex.Box(-465,-1,660,-464,0,660);
            return List.of(new StructureStartData(KEY.toString(),"test:span",x,z,box,
                    List.of(new StructureStartData.Piece("test:room",box,"test:pool")),0));
        }
        public void buildTerrain(int x,int z,ChunkAccess<BlockState,NBTTagCompound> out) {
            if ("live".equals(PASS)) {
                for (int i=0;i<16;i++) for (int j=0;j<16;j++) {
                    out.setBlockState(i,-1,j,BlockState.of(Block.stone,0));
                    out.setBlockState(i,-64,j,BlockState.of(Block.cobblestone,0));
                    if (x==0 && z==0 && i>=4 && i<=11 && j>=6 && j<=12)
                        out.setBlockState(i,317,j,BlockState.of(Block.oreGold,0));
                }
                for (int i=0;i<16;i++) {
                    int height=1+Math.floorMod(x*16+i+z,5);
                    for (int y=0;y<height;y++) out.setBlockState(i,y,15,BlockState.of(Block.cobblestone,0));
                }
                out.setBlockState(3,319,4,BlockState.of(Block.oreDiamond,0));
                return;
            }
            check(!PASS.equals("reopen") || x!=-30 || z!=41,"regeneration");
            if (z==91 && x>=96 && x<=160 && x%32==0) {
                check(PASS.equals("create"),"checkpoint regeneration");
                out.setBlockState(8,-1,8,states().get(1));
                var stone = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(Block.stone).toString();
                out.getBlockTicks().schedule(stone,x*16+8,-1,z*16+8,600,0,1);
            }
            if (z==41 && (x==-30 || x==-29)) {
                out.addReferenceForStructure("test:span",-30,41);
                if (x==-29) out.setBlockState(0,-1,4,states().get(1));
                else {
                    out.setStartForStructure(createStructures(x,z).getFirst());
                    out.setBlockState(15,-1,4,BlockState.of(Block.chest,2));
                    var chest = new TileEntityChest();
                    chest.xCoord=-465;
                    chest.yCoord=-1;
                    chest.zCoord=660;
                    chest.setInventorySlotContents(0,new ItemStack(Block.stone,2,0));
                    var tag = new NBTTagCompound();
                    chest.writeToNBT(tag);
                    out.setBlockEntityNbt(tag);
                    out.addEntity(itemTag);
                    out.setBlockState(12,-1,4,states().get(1));
                    out.setBlockState(13,-1,4,BlockState.of(Block.waterStill,0));
                    var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
                    out.getBlockTicks().schedule(blocks.getKey(Block.stone).toString(),-468,-1,660,600,1,0);
                    out.getFluidTicks().schedule(blocks.getKey(Block.waterStill).toString(),-467,-1,660,600,1,1);
                }
            }
            out.addStructureBounds("test:gallery",new int[]{x*16,-64,z*16,x*16+15,319,z*16+15});
            for (int i=0;i<MARKERS.length;i++) out.setBlockState(3,MARKERS[i],4,states().get(i+1));
        }
    }

    private void startPiston(WorldServer world, Chunk chunk) throws Exception {
        int x = -475, y = 300, z = 666;
        var level = (WorldBlockStateAccess)(Object)world;
        var start = new BlockPos(x+1,y,z);
        var end = start.offset(1,0,0);
        var state = ((BlockStateAccess)(Object)cargo).defaultBlockState().setValue(Marker.ACTIVE,true);
        var next = ((BlockStateAccess)(Object)marker).defaultBlockState().setValue(Marker.ACTIVE,true);
        for (int dx=-1; dx<=3; dx++) world.setBlock(x+dx,y,z,0,0,0);
        level.setBlock(start,state,0);
        level.setBlock(end,next,0);
        var tile = (CargoTile)world.getBlockTileEntity(x+1,y,z);
        tile.getPersistentData().setInteger("payload", 42);
        world.setBlock(x,y,z,Block.pistonStickyBase.blockID,5,0);
        world.setBlock(x-1,y,z,Block.blockRedstone.blockID,0,0);
        check(Block.pistonStickyBase.onBlockEventReceived(world,x,y,z,0,5),"extend piston at 300");
        check(tile.isInvalid(), "source tile still active");
        var moving = (TileEntityPiston)world.getBlockTileEntity(x+2,y,z);
        var packet = (Packet132TileEntityData)moving.getDescriptionPacket();
        check(!packet.data.hasKey("MovedTile"), "piston packet leaked private data");
        var entry = WorldgenLayout.snapshot().dimensions().get(world.getDimensionId());
        var copy = WorldgenChunkData.decode(world,chunk.xPosition,chunk.zPosition,entry,WorldgenChunkData.encode(chunk,entry));
        var display = (TileEntityPiston)copy.getChunkBlockTileEntity((x+2)&15,y,z&15);
        check(display != null && display.getStoredBlockID() == cargo.blockID, "missing moving display");
    }

    private void finishPiston(WorldServer world) {
        int x = -475, y = 300, z = 666;
        var level = (WorldBlockStateAccess)(Object)world;
        var start = new BlockPos(x+1,y,z);
        var end = start.offset(1,0,0);
        var state = ((BlockStateAccess)(Object)cargo).defaultBlockState().setValue(Marker.ACTIVE,true);
        var next = ((BlockStateAccess)(Object)marker).defaultBlockState().setValue(Marker.ACTIVE,true);
        for (int dx=3; dx>0; dx--) {
            var piston = (TileEntityPiston)world.getBlockTileEntity(x+dx,y,z);
            for (int tick=0; tick<3; tick++) piston.updateEntity();
        }
        check(level.getBlockState(end).equals(state) && level.getBlockState(end.offset(1,0,0)).equals(next), "chain state");
        var landed = (CargoTile)world.getBlockTileEntity(x+2,y,z);
        check(landed.xCoord == x+2 && landed.getPersistentData().getInteger("payload") == 42, "push payload");
        world.setBlock(x-1,y,z,0,0,0);
        check(Block.pistonStickyBase.onBlockEventReceived(world,x,y,z,1,5),"sticky retraction");
        ((TileEntityPiston)world.getBlockTileEntity(x+1,y,z)).clearPistonTileEntity();
        ((TileEntityPiston)world.getBlockTileEntity(x,y,z)).clearPistonTileEntity();
        check(level.getBlockState(start).equals(state) && level.getBlockState(end).isAir(), "pull state");
        var returned = (CargoTile)world.getBlockTileEntity(x+1,y,z);
        check(returned.xCoord == x+1 && returned.getPersistentData().getInteger("payload") == 42, "pull payload");
        for (int dx=0; dx<=3; dx++) world.setBlock(x+dx,y,z,0,0,0);
    }

    private static boolean action(ServerPlayer player, String name) {
        var holder = player.mcServer.getAdvancements().get(Identifier.parse("worldgen_probe:actions"));
        return player.getAdvancements().getOrStartProgress(holder).getCriterion(name).isDone();
    }

    private static boolean completed(ServerPlayer player, String path) {
        var holder = player.mcServer.getAdvancements().get(Identifier.parse("mite:" + path));
        return player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    private static void takeResult(ServerPlayer player, ItemStack output) {
        var input = new InventoryBasic("input", false, 1);
        input.setInventorySlotContents(0, new ItemStack(Item.stick));
        var slot = new SlotCrafting(player, input, new InventoryBasic("result", false, 1), 0, 0, 0);
        slot.crafting_result = new CraftingResult(output, 1, null, null).setConsumption(1);
        slot.onPickupFromSlot(player, output);
        check(input.getStackInSlot(0) == null, "result must consume input");
    }

    private static void verifyPersonalProgress(ServerPlayer first, ServerPlayer second) {
        var world = first.worldObj;
        first.inventory.setInventorySlotContents(0, new ItemStack(Item.leather));
        check(!completed(first, "husbandry/kill_cow"), "inventory transfer is not pickup");
        var leather = new EntityItem(world, first.posX, first.posY, first.posZ, new ItemStack(Item.leather));
        leather.delayBeforeCanPickup = 0;
        leather.onCollideWithPlayer(first);
        check(leather.isDead && completed(first, "husbandry/kill_cow"), "leather pickup");
        takeResult(first, new ItemStack(Item.pickaxeCopper));
        check(!completed(first, "story/build_better_pickaxe"), "copper tool");
        takeResult(first, new ItemStack(Item.pickaxeAdamantium));
        check(completed(first, "story/build_better_pickaxe") && completed(first, "nether/crystal_breaker")
                && (world.getWorldInfo().getVillageConditions() & 16) != 0, "advanced tool and village");
        takeResult(first, new ItemStack(Block.enchantmentTable));
        takeResult(second, new ItemStack(Block.enchantmentTableEmerald));
        check(completed(first, "story/enchantments") && completed(second, "story/enchantments"), "table variants");
        var info = world.getWorldInfo();
        if ("reopen".equals(PASS)) check(info.hasAchievementUnlocked(AchievementList.bookcase)
                && !completed(first, "story/bookcase"), "restore world first separately");
        takeResult(first, new ItemStack(Block.bookShelf));
        check(info.hasAchievementUnlocked(AchievementList.bookcase) && !completed(second, "story/bookcase"), "shared library");
        takeResult(second, new ItemStack(Block.bookShelf));
        check(completed(second, "story/bookcase")
                && first.getEntityName().equals(info.getWorldAchievement(AchievementList.bookcase).username), "keep first owner");
    }

    private void verifyAdvancements(WorldServer world) throws Exception {
        check(world.isUnderworld(), "mantle dimension");
        var miner = new ServerPlayer(world.getMinecraftServer(), world, "Miner", new ItemInWorldManager(world));
        new NetServerHandler(world.getMinecraftServer(), new Endpoint().network, miner);
        miner.theItemInWorldManager.setGameType(EnumGameType.SURVIVAL);
        var viewer = new ServerPlayer(world.getMinecraftServer(), world, "Viewer", new ItemInWorldManager(world));
        new NetServerHandler(world.getMinecraftServer(), new Endpoint().network, viewer);
        viewer.theItemInWorldManager.setGameType(EnumGameType.SURVIVAL);
        var holder = world.getMinecraftServer().getAdvancements().get(Identifier.parse("mite:nether/portal_to_nether"));
        var mined = miner.getAdvancements().getOrStartProgress(holder);
        var seen = viewer.getAdvancements().getOrStartProgress(holder);
        int x = 38, z = 38;
        // R196 randomizes its vision ray. Enclose the eye position on all sides below Y=5.
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 4; y++) {
            boolean inside = dx == 0 && dz == 0 && (y == 2 || y == 3);
            world.setBlock(x + dx, y, z + dz, inside ? 0 : Block.mantleOrCore.blockID, 0, 2);
        }
        miner.setPosition(x + .5, 2, z + .5);
        viewer.setPosition(x + .5, 2, z + .5);
        miner.dimension = viewer.dimension = world.getDimensionId();
        var view = (WorldBlockStateAccess)(Object)world;
        view.setBlock(new BlockPos(x + 1, 2, z), ((BlockStateAccess)(Object)marker).defaultBlockState(), 0);
        check(miner.theItemInWorldManager.tryHarvestBlock(x + 1, 2, z), "mantle harvest");
        check(mined.isDone() && mined.getCriterion("mined").isDone() && !seen.isDone(), "mantle mining path");
        world.setBlock(x + 1, 2, z, Block.mantleOrCore.blockID, 0, 2);
        verifyPersonalProgress(miner, viewer);
        viewer.ticksExisted = 20;
        viewer.onUpdate();
        check(action(viewer, "tick") && action(viewer, "location"), "player tick criteria");
        check(seen.isDone() && seen.getCriterion("visible").isDone(), "mantle vision path");
        viewer.mountEntity(new EntityPig(world));
        check(action(viewer, "started_riding"), "mounted player");
        viewer.mountEntity(null);
        viewer.setHeldItemStack(new ItemStack(Item.bread));
        viewer.getHeldItemStack().onItemUseFinish(world, viewer);
        check(action(viewer, "consume_item"), "food consumption");
        viewer.tryToSleepInBedAt(x, 2, z);
        check(!action(viewer, "slept_in_bed"), "failed sleep attempt");
        var surface = world.getMinecraftServer().worldServerForDimension(0);
        var sleeper = new ServerPlayer(world.getMinecraftServer(), surface, "Sleeper", new ItemInWorldManager(surface));
        new NetServerHandler(world.getMinecraftServer(), new Endpoint().network, sleeper);
        sleeper.dimension = 0;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int y = 210; y <= 214; y++) {
            boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3 || y == 210 || y == 214;
            surface.setBlock(x + dx, y, z + dz, wall ? Block.stone.blockID : 0, 0, 2);
        }
        surface.setBlock(x, 211, z, Block.bed.blockID, 0, 2);
        surface.setBlock(x, 211, z + 1, Block.bed.blockID, 8, 2);
        sleeper.setPosition(x + .5, 211, z + .5);
        check(sleeper.isEntityAlive() && !sleeper.inBed(), "sleeper state");
        long time = surface.getTotalWorldTime();
        long day = time - Math.floorMod(time, 24000L);
        try {
            surface.setTotalWorldTime(day + 6000);
            sleeper.tryToSleepInBedAt(x, 211, z + 1);
            check(!sleeper.inBed() && !action(sleeper, "slept_in_bed"), "daytime sleep");
            surface.setTotalWorldTime(day + 18000);
            sleeper.tryToSleepInBedAt(x, 211, z + 1);
            check(sleeper.inBed() && action(sleeper, "slept_in_bed"), "nighttime sleep");
        } finally {
            surface.setTotalWorldTime(time);
        }
        System.out.println("Advancement mantle paths verified");
    }

    private void verifyBlockHooks(WorldServer world) throws Exception {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(world,UUID.randomUUID(),"BlockProbe");
        int x=42, y=200, z=42;
        player.setPosition(x,y,z+2);
        var view = (WorldBlockStateAccess)(Object)world;
        var pos = new BlockPos(x,y,z);
        var active = ((BlockStateAccess)(Object)marker).defaultBlockState().setValue(Marker.ACTIVE,true);
        view.setBlock(pos,active,0);
        var size = new PathPoint(1,1,1);
        check(PathFinder.func_82565_a(player,x,y,z,size,false,false,false)==1,"path through open state");
        check(PathFinder.func_82565_a(player,x+1,y,z,size,false,false,false)==-3,"adjacent path");
        check(world.getIndirectPowerLevelTo(x,y,z,1)==9,"weak power");
        check(BlockRedstoneWire.isPowerProviderOrWire(world,x,y,z,1)
                && !BlockRedstoneWire.isPowerProviderOrWire(world,x,y,z,2),"wire direction");
        var spawn = EntityPlayer.verifyRespawnCoordinates(world,new ChunkCoordinates(x,y,z),false);
        check(spawn != null && spawn.posY==y+1,"respawn position");
        view.setBlock(pos.offset(1,0,0),active,0);
        check(Block.doesBlockHideAdjacentSide(world,x+1,y,z,marker,5),"neighbor occlusion");
        world.setBlockToAir(x+1,y,z);
        view.setBlock(pos.above(),active,0);
        var menu = new ContainerEnchantment(player,world,x-2,y,z);
        var count = ContainerEnchantment.class.getDeclaredMethod("getNumAccessibleBookshelves");
        count.setAccessible(true);
        check((int)count.invoke(menu)==3,"fractional enchanting power");
        world.setBlockToAir(x,y+1,z);
        check(player.theItemInWorldManager.tryHarvestBlock(x,y,z),"harvest probe");
        int reward=0;
        for (Object object : world.loadedEntityList) {
            if (object instanceof EntityXPOrb orb && !orb.isDead && orb.getDistanceSq(x+.5,y+.5,z+.5)<1) {
                reward += orb.getXpValue();
                orb.setDead();
            }
        }
        check(reward==5,"replacement harvest XP "+reward);
    }

    private void verifyTransactions(WorldServer world) {
        var level = (net.neoforged.neoforge.common.extensions.ILevelExtension)(Object)world;
        var view = (WorldBlockStateAccess)(Object)world;
        int x = 40, y = PASS.equals("create") ? 203 : 204, z = 40;
        var pos = new BlockPos(x,y,z);
        var state = ((BlockStateAccess)(Object)marker).defaultBlockState().setValue(Marker.ACTIVE,true);
        var chunk = world.getChunkFromChunkCoords(x >> 4,z >> 4);
        java.util.function.BooleanSupplier pending = () -> {
            var entries = (List<?>)world.getPendingBlockUpdates(chunk,false);
            return entries != null && entries.stream().map(NextTickListEntry.class::cast)
                    .anyMatch(e -> e.xCoord==x && e.yCoord==y && e.zCoord==z);
        };
        world.setBlock(x,y,z,Block.chest.blockID,2,0);
        var chest = (TileEntityChest)world.getBlockTileEntity(x,y,z);
        chest.setInventorySlotContents(0,new ItemStack(Block.stone,3,0));
        var events = new java.util.ArrayList<String>();
        try (var outer = level.beginTransaction()) {
            outer.watch(pos,2);
            chest.setInventorySlotContents(0,null);
            outer.afterRollback(() -> events.add("outer"));
            try (var inner = level.beginTransaction()) {
                view.setBlock(pos,state,3);
                world.scheduleBlockUpdateWithPriority(x,y,z,marker.blockID,100,1);
                inner.afterCommit(() -> events.add("commit"));
                inner.afterRollback(() -> events.add("inner"));
                inner.commit();
            }
            check(view.getBlockState(pos).equals(state) && outer.changes().size()==1,"merged write");
            check(!pending.getAsBoolean() && events.isEmpty(),"early transaction effect");
        }
        chest = (TileEntityChest)world.getBlockTileEntity(x,y,z);
        check(chest.getStackInSlot(0).stackSize==3 && !chest.isInvalid(),"rollback inventory");
        check(events.equals(List.of("inner","outer")) && !pending.getAsBoolean(),"rollback effects");
        try (var edit = level.beginTransaction()) {
            var inventory = net.neoforged.neoforge.transfer.item.VanillaContainerWrapper.of(chest);
            var first = net.neoforged.neoforge.transfer.RangedResourceHandler.ofSingleIndex(inventory,0);
            var second = net.neoforged.neoforge.transfer.RangedResourceHandler.ofSingleIndex(inventory,1);
            check(net.neoforged.neoforge.transfer.ResourceHandlerUtil.move(first,inventory,r->true,1,null)==0,
                    "transfer through alias");
            check(net.neoforged.neoforge.transfer.ResourceHandlerUtil.move(first,second,r->true,1,null)==1 &&
                    chest.getStackInSlot(0).stackSize==2 && chest.getStackInSlot(1).stackSize==1,"native batch");
        }
        chest = (TileEntityChest)world.getBlockTileEntity(x,y,z);
        check(chest.getStackInSlot(0).stackSize==3 && chest.getStackInSlot(1)==null,"rollback native transfer");
        var saved = net.neoforged.neoforge.common.util.BlockSnapshot.create(world,pos);
        chest.setInventorySlotContents(0,null);
        try (var outer = level.beginTransaction()) {
            view.setBlock(pos,state,2);
            try (var inner = level.beginTransaction()) {
                check(saved.restore() && inner.changes().size()==1,"transactional snapshot restore");
            }
            check(view.getBlockState(pos).equals(state),"savepoint state");
            world.scheduleBlockUpdate(x,y,z,marker.blockID,100);
            outer.afterCommit(() -> events.add("done"));
            outer.commit();
        }
        check(pending.getAsBoolean() && events.getLast().equals("done"),"committed tick");
        try (var tx = level.beginTransaction()) {
            tx.afterCommit(() -> { throw new IllegalArgumentException("first"); });
            tx.afterCommit(() -> events.add("published"));
            tx.afterCommit(() -> { throw new IllegalStateException("last"); });
            tx.afterRollback(() -> events.add("refunded"));
            try { tx.commit(); throw new AssertionError("missing publication error"); }
            catch (net.neoforged.neoforge.common.util.WorldTransaction.PublicationException expected) {
                check(expected.getSuppressed().length==2 && tx.state().name().equals("COMMITTED"),"publication");
            }
        }
        check(events.getLast().equals("published"),"publication continued without refund");
        CargoTile tile;
        try (var tx = level.beginTransaction()) {
            world.setBlock(x,y,z,cargo.blockID,0,2);
            tile = (CargoTile)world.getBlockTileEntity(x,y,z);
            check(tile != null && tile.loads == 0,"early tile load");
            tx.commit();
        }
        check(tile.loads == 1,"committed tile load");
        try (var tx = level.beginTransaction()) {
            world.setBlock(x,y,z,0,0,2);
            check(tile.removals == 0,"early tile removal");
        }
        var restored = (CargoTile)world.getBlockTileEntity(x,y,z);
        check(tile.removals == 1 && restored.loads == 1 && restored != tile,"restored tile lifecycle");
        world.setBlock(x,y,z,0,0,0);
    }

    private static void verifySpecialItems(Observer observer) throws java.io.IOException {
        var player = observer.player;
        var previous = player.getHeldItemStack();
        var book = new ItemStack(Item.writableBook);
        book.set(DataComponents.REPAIR_COST, 7);
        var rule = DataComponentMatchers.builder().exact(DataComponents.REPAIR_COST, 7).build();
        check(rule.test(book), "book repair cost");
        var water = new FluidStack(Fluids.WATER, 1000);
        var target = PredicateTargets.ofId(Identifier.parse("minecraft:water"));
        var json = new ComponentData().fluidIngredient(target, rule, true);
        var lookup = net.minecraft.core.HolderLookup.Provider.builtins();
        var ingredient = FluidIngredient.CODEC.parse(net.minecraft.resources.RegistryOps.forLookup(lookup), json).getOrThrow();
        var bytes = new java.io.ByteArrayOutputStream();
        book.set(MiteDataComponents.HARVEST_LEVEL, 3);
        var mixed = DataComponentMatchers.builder().exact(DataComponents.REPAIR_COST, 7)
                .matching(DataComponentPredicates.HARVEST_LEVEL, MinMaxBounds.Ints.atLeast(2)).build();
        DataComponentMatchers.STREAM_CODEC.encode(new net.minecraft.network.RegistryFriendlyByteBuf(
                new java.io.DataOutputStream(bytes), lookup), mixed);
        var decoded = DataComponentMatchers.STREAM_CODEC.decode(new net.minecraft.network.RegistryFriendlyByteBuf(
                new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())), lookup));
        check(decoded.equals(mixed) && decoded.test(book), "exact and partial component wire dispatch");
        var input = net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(mixed, Item.writableBook);
        var combined = IntersectionIngredient.of(input, Ingredient.of(Item.writableBook));
        bytes.reset();
        Ingredient.CONTENTS_STREAM_CODEC.encode(new net.minecraft.network.RegistryFriendlyByteBuf(
                new java.io.DataOutputStream(bytes), lookup), combined);
        var received = Ingredient.CONTENTS_STREAM_CODEC.decode(new net.minecraft.network.RegistryFriendlyByteBuf(
                new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())), lookup));
        check(received.test(book) && !received.test(new ItemStack(Item.writableBook)), "direct nested component ingredient");

        ingredient = CompoundFluidIngredient.of(ingredient, FluidIngredient.of(Fluids.LAVA));
        bytes.reset();
        FluidIngredient.STREAM_CODEC.encode(new net.minecraft.network.RegistryFriendlyByteBuf(
                new java.io.DataOutputStream(bytes), lookup), ingredient);
        ingredient = FluidIngredient.STREAM_CODEC.decode(new net.minecraft.network.RegistryFriendlyByteBuf(
                new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())), lookup));
        check(!ingredient.test(water), "missing fluid component");
        water.set(DataComponents.REPAIR_COST, 7);
        check(ingredient.test(water), "strict fluid value");
        water.set(DataComponents.REPAIR_COST, 9);
        check(!ingredient.test(water), "different fluid value");
        water.set(DataComponents.REPAIR_COST, 7);
        water.set(MiteDataComponents.HARVEST_LEVEL, 2);
        check(!ingredient.test(water), "unconstrained extra fluid component");
        player.setHeldItemStack(book);
        int slot = player.inventory.currentItem;
        observer.client.session.send(PacketFlow.SERVERBOUND,
                new BookEdit(slot, 0, Collections.nCopies(BookEdit.PART, "书页"), false, null));
        observer.pump();
        check(player.getHeldItemStack() == book, "partial book edit");
        observer.client.session.send(PacketFlow.SERVERBOUND,
                new BookEdit(slot, BookEdit.PART, List.of("last"), true, "Title"));
        observer.pump();
        var signed = player.getHeldItemStack();
        var content = signed.get(DataComponents.WRITTEN_BOOK_CONTENT);
        check(signed.getItem() == Item.writtenBook && signed.getMaxStackSize() == 16
                && content.author().equals(player.getCommandSenderName()) && content.pages().size() == 26
                && content.pages().getLast().raw().getString().equals("last") && signed.get(DataComponents.REPAIR_COST) == 7,
                "signed book transfer");
        player.setHeldItemStack(previous);

        var styled = net.minecraft.network.chat.Component.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("""
                {"text":"title","bold":true,"extra":["!"]}
                """)).getOrThrow();
        signed.set(DataComponents.CUSTOM_NAME, styled);
        signed.set(DataComponents.LORE, new DataComponents.ItemLore(List.of(net.minecraft.network.chat.Component.literal("plain"), styled)));
        signed.set(DataComponents.WRITTEN_BOOK_CONTENT, new net.minecraft.world.item.component.WrittenBookContent(
                new net.minecraft.server.network.Filterable<>("private title", Optional.of("public")), content.author(), 0,
                List.of(new net.minecraft.server.network.Filterable<>(styled, Optional.of(net.minecraft.network.chat.Component.literal("safe")))), true));
        var persisted = ItemStack.loadItemStackFromNBT(signed.writeToNBT(new NBTTagCompound()));
        check(persisted.get(DataComponents.CUSTOM_NAME).equals(styled)
                && persisted.get(DataComponents.LORE).lines().getLast().equals(styled)
                && persisted.get(DataComponents.WRITTEN_BOOK_CONTENT).title().get(true).equals("public")
                && persisted.get(DataComponents.WRITTEN_BOOK_CONTENT).pages().getFirst().raw().equals(styled),
                "rich text and filtered book persistence");

        var grid = new InventoryCrafting(player.inventoryContainer, 2, 2);
        grid.setInventory(new ItemStack[]{new ItemStack(Item.paper), new ItemStack(Item.gunpowder),
                new ItemStack(Item.gunpowder), null});
        var recipe = new RecipeFireworks();
        check(recipe.matches(grid, observer.world), "rocket recipe");
        var rocket = recipe.getCraftingResult(grid).item_stack;
        var launched = new EntityFireworkRocket(observer.world, 0, 64, 0, rocket);
        rocket.stackSize = 0;
        var tag = new NBTTagCompound();
        launched.writeEntityToNBT(tag);
        var saved = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("FireworksItem"));
        check(saved.stackSize == 1 && saved.get(DataComponents.FIREWORKS).flightDuration() == 2, "rocket snapshot");

        saved.set(DataComponents.FIREWORKS, new net.minecraft.world.item.component.Fireworks(255, List.of()));
        var highFlight = new NBTTagCompound();
        new EntityFireworkRocket(observer.world, 0, 64, 0, saved).writeEntityToNBT(highFlight);
        check(highFlight.getInteger("LifeTime") >= 2560 && ItemStack.loadItemStackFromNBT(
                highFlight.getCompoundTag("FireworksItem")).get(DataComponents.FIREWORKS).flightDuration() == 255,
                "unsigned flight duration");

        var map = new ItemStack(Item.map, 1, 37);
        map.set(DataComponents.REPAIR_COST, 5);
        grid.setInventory(new ItemStack[]{map, new ItemStack(Item.emptyMap), null, null});
        var copies = new RecipesMapCloning().getCraftingResult(grid).item_stack;
        check(copies.stackSize == 2 && copies.get(DataComponents.REPAIR_COST) == 5
                && copies.get(DataComponents.MAP_ID).id() == 37, "map patch copy");

        var tinted = new ItemStack(Item.potion, 1, 8194);
        var tint = new NBTTagCompound();
        tint.setInteger("CustomPotionColor", 0x778899);
        tinted.setTagCompound(tint);
        var formula = tinted.get(DataComponents.POTION_CONTENTS);
        check(formula.getColor() == 0x778899 && formula.potion().orElseThrow().unwrapKey().orElseThrow().identifier().equals(Identifier.parse("minecraft:swiftness")), "native potion tint");
        var potion = new ItemStack(Item.potion);
        potion.set(DataComponents.POTION_CONTENTS, new PotionContents(formula.potion(), Optional.of(0x445566), List.of(), Optional.empty()));
        check(!ItemPotion.isBottleOfWater(potion), "custom potion treated as water");
        var stand = new TileEntityBrewingStand();
        stand.setWorldObj(observer.world);
        stand.setInventorySlotContents(0, potion);
        stand.setInventorySlotContents(3, new ItemStack(Item.gunpowder));
        stand.updateEntity();
        check(stand.getBrewTime() > 0, "brewing custom formula");
        stand.setBrewTime(1);
        stand.updateEntity();
        var brewed = stand.getStackInSlot(0);
        check(!action(observer.player, "brewed_potion"), "brewing without taking output");
        var menu = new ContainerBrewingStand(observer.player, stand);
        menu.getSlot(0).onPickupFromSlot(observer.player, brewed);
        check(action(observer.player, "brewed_potion"), "claimed brew");
        var contents = brewed.get(DataComponents.POTION_CONTENTS);
        var projectile = new EntityPotion(observer.world, 0, 64, 0, brewed);
        brewed.stackSize = 0;
        check(projectile.getItemStack().stackSize == 1
                && contents.equals(projectile.getItemStack().get(DataComponents.POTION_CONTENTS)), "thrown potion snapshot");
        check(ItemPotion.isSplash(brewed.getItemSubtype()) && contents.potion().equals(formula.potion())
                && contents.getColor() == 0x445566 && contents.hasEffects(), "brewed splash contents");
    }
}

package smoke;

import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.*;
import org.lwjglx.opengl.Display;
import org.lwjglx.opengl.DisplayMode;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.client.renderer.RenderSections;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionLogin;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenChunkData;

/** Real client worlds and providers, without a socket or game loop. Optional GPU grid test. */
final class ClientColumnProbe {
    private static final class OfflineHandler extends NetClientHandler implements DimensionLogin.Access {
        private DimensionLogin login;
        private OfflineHandler() throws IOException { super(null,(IntegratedServer)null); }
        public DimensionLogin dimensions$table() { return login; }
    }

    static void run() throws Exception {
        if (!Boolean.getBoolean("probe.worldgenGrid")) {
            checkWorlds(null);
            return;
        }
        net.minecraft.core.registries.BuiltInRegistries.freeze();
        Display.setTitle("Highway worldgen grid");
        Display.setDisplayMode(new DisplayMode(640,360));
        Display.create();
        try {
            System.out.println("Grid driver "+Display.getAdapter()+" "+Display.getVersion());
            OpenGlHelper.initializeTextures();
            Tessellator.instance = new TessellatorMITE();
            var client = shell(Minecraft.class);
            Minecraft.theMinecraft = client;
            client.gameSettings = new GameSettings();
            Block.stone.registerIcons(name -> {
                var icon = new TextureAtlasSprite(name) {};
                icon.setIconWidth(16);
                icon.setIconHeight(16);
                icon.initSprite(16,16,0,0,false);
                return icon;
            });
            var distance = GameSettings.class.getDeclaredField("renderDistance");
            distance.setAccessible(true);
            distance.setInt(client.gameSettings,3);
            checkWorlds(new RenderGlobal(client));
        } finally {
            Display.destroy();
        }
    }

    private static void checkWorlds(RenderGlobal renderer) throws Exception {
        // All host handler constructors start network threads. The world only reads mapStorage and login.
        var handler = shell(OfflineHandler.class);
        handler.mapStorage = new MapStorage(null);
        var settings = new WorldSettings(196L,EnumGameType.SURVIVAL,true,false,WorldType.DEFAULT,false);
        var columns = new WorldgenChunkData.ClientColumns();
        for (int id : new int[]{2,3,0}) {
            var range = id==2 ? new HeightRange(-64,384) : new HeightRange(0,256);
            var entry = id==0 ? null : entry(id,range);
            if (entry!=null) handler.login = login(id,entry);
            var world = new WorldClient(handler,settings,id,1,new Profiler(),null,0,0);
            if (world.getHeight()!=range.height() || world.getDimensionId()!=id) throw new AssertionError("Client layout "+id);
            var provider = (ChunkProviderClient)world.getChunkProvider();
            if (renderer!=null) checkGrid(renderer,world,range);
            if (id==0) {
                if (provider.loadChunk(-1,2).storageArrays.length!=16) throw new AssertionError("Classic geometry");
                continue;
            }
            var client = (WorldgenChunkData.Cache)(Object)provider;
            var cache = columns.bind(client);
            if (renderer!=null) {
                var column = new Chunk(world,-8,15);
                int builds = WorldRenderer.chunksUpdated;
                for (int boundary : new int[]{range.minY(),range.getMaxY()}) {
                    var section = column.storageArrays[range.sectionIndex(boundary)];
                    section.setExtBlockID(7,boundary&15,8,Block.stone.blockID);
                    cache.highway$publish(-8,15,column);
                    var mesh = renderer.getWorldRendererFor(-121,boundary,248);
                    mesh.updateRenderer();
                    if (!mesh.isInitialized || mesh.skipAllRenderPasses())
                        throw new AssertionError("Missing boundary geometry "+boundary);
                    section.setExtBlockID(7,boundary&15,8,0);
                    cache.highway$publish(-8,15,column);
                    mesh.updateRenderer();
                    if (!mesh.skipAllRenderPasses()) throw new AssertionError("Stale boundary geometry "+boundary);
                }
                if (WorldRenderer.chunksUpdated-builds!=2) throw new AssertionError("Boundary rebuild count");
                System.out.println("Boundary meshes built and cleared "+id);
            }
            if (renderer!=null) ClientFrameProbe.verify(renderer,world,entry,cache);
            var original = new Chunk(world,-1,2);
            cache.highway$publish(-1,2,original);
            var next = new Chunk(world,-1,2);
            int y = range.minY();
            next.storageArrays[0].setExtBlockID(0,0,0,Block.signPost.blockID);
            var sign = new TileEntitySign();
            next.setChunkBlockTileEntity(0,y,0,sign);
            cache.highway$publish(-1,2,next);
            if (provider.provideChunk(-1,2)!=original || !original.isChunkLoaded
                    || world.getBlockTileEntity(-16,y,32)!=sign || !world.loadedTileEntityList.contains(sign))
                throw new AssertionError("Client FULL "+id);
            columns.clear();
            if (client.highway$current(-1,2)!=null || original.isChunkLoaded) throw new AssertionError("Client unload "+id);
            checkRenderQueue(world,range);
        }
        System.out.println("Client column lifecycle verified");
    }

    private static void checkGrid(RenderGlobal renderer,WorldClient world,HeightRange range) throws Exception {
        var old = renderer.worldRenderers;
        Display.releaseChunks();
        renderer.setWorldAndLoadRenderers(world);
        if (old!=null) for (var mesh : old)
            if (mesh.worldObj!=null) throw new AssertionError("Old grid retained a world");
        var grid = renderer.worldRenderers;
        if (grid.length!=25*range.sectionCount()) throw new AssertionError("Grid size "+grid.length);
        var move = RenderGlobal.class.getDeclaredMethod("markRenderersForNewPosition",int.class,int.class,int.class);
        move.setAccessible(true);
        for (int z : new int[]{-248,248}) for (int y : new int[]{range.minY(),range.getMaxY(),range.minY()}) {
            move.invoke(renderer,-121,y,z);
            for (int i=0;i<range.sectionCount();i++) {
                int origin = range.minY()+i*16;
                var mesh = renderer.getWorldRendererFor(-121,origin,z);
                if (mesh==null || mesh.worldObj!=world || !mesh.isRenderingCoords(-121,origin+15,z))
                    throw new AssertionError("Missing renderer at "+origin);
            }
        }
        System.out.println("Grid dimension "+world.getDimensionId()+" sections "+grid.length);
    }

    private static <T> T shell(Class<T> type) throws ReflectiveOperationException {
        var ctor = sun.reflect.ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(type,Object.class.getDeclaredConstructor());
        return type.cast(ctor.newInstance());
    }

    // Constructors allocate GL lists. Supply a single vertical column to exercise the
    // actual transformed markBlocksForUpdate and disconnect paths without a GL context.
    private static void checkRenderQueue(WorldClient world,HeightRange range) throws Exception {
        var render = shell(RenderGlobal.class);
        var queue = new ArrayList<WorldRenderer>();
        var lists = new ArrayList<WorldRenderer>();
        var damage = new HashMap<Integer,Object>();
        var grid = new WorldRenderer[range.sectionCount()];
        for (int i=0;i<grid.length;i++) {
            var mesh = grid[i] = shell(WorldRenderer.class);
            mesh.worldObj = world;
            mesh.skipRenderPass = new boolean[2];
        }
        render.worldRenderers = grid;
        render.tileEntities = new ArrayList<>();
        set(render,"theWorld",world);
        set(render,"renderChunksWide",1);
        set(render,"renderChunksDeep",1);
        set(render,"renderChunksTall",grid.length);
        set(render,"worldRenderersToUpdate",queue);
        set(render,"sortedWorldRenderers",grid.clone());
        set(render,"glRenderLists",lists);
        set(render,"damagedBlocks",damage);
        set(render,"highway$sections",new RenderSections(range));
        world.addWorldAccess(render);
        int low=range.minY(), high=range.getMaxY();
        render.markBlocksForUpdate(0,low-20,0,0,low-1,0);
        render.markBlocksForUpdate(0,high+1,0,0,high+20,0);
        if (!queue.isEmpty()) throw new AssertionError("Wrapped outside mesh");
        render.markBlockForUpdate(0,low,0);
        render.markBlockForUpdate(0,high,0);
        if (!queue.equals(java.util.List.of(grid[0],grid[grid.length-1]))) throw new AssertionError("Mesh edges");
        render.markBlocksForUpdate(0,low,0,0,high,0);
        if (queue.size()!=grid.length) throw new AssertionError("Duplicate or missing mesh");
        lists.add(grid[0]);
        damage.put(1,new Object());
        render.tileEntities.add(new TileEntitySign());
        render.setWorldAndLoadRenderers(null);
        if (!queue.isEmpty() || !lists.isEmpty() || !damage.isEmpty() || !render.tileEntities.isEmpty()
                || render.worldRenderers!=null) throw new AssertionError("Stale render queue");
        for (var mesh : grid) if (mesh.worldObj!=null) throw new AssertionError("Retained world");
        System.out.println("Client mesh queue verified "+grid.length);
    }

    private static void set(RenderGlobal render,String name,Object value) throws ReflectiveOperationException {
        var field = RenderGlobal.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(render,value);
    }

    private static WorldgenLayout.Entry entry(int id,HeightRange range) {
        var key = Identifier.parse("test:client"+id);
        int slot = BiomeGenBase.plains.biomeID;
        var layout = new DimensionManifest.Layout(range,range,range.height(),id==2,false,0,
                "test:generator",1,1,"0".repeat(64));
        return new WorldgenLayout.Entry(key,layout,new TreeMap<>(Map.of(Identifier.parse("test:plain"),slot)));
    }

    private static DimensionLogin login(int id,WorldgenLayout.Entry entry) throws IOException {
        var key = entry.key();
        int slot = entry.biomes().get(entry.biomes().firstKey());
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeByte(2);
        out.writeByte(1);
        out.writeByte(id);
        out.writeUTF(key.toString());
        out.writeBoolean(id==2);
        out.writeFloat(0);
        out.writeInt(ClientFrameProbe.sky(id));
        out.writeInt(ClientFrameProbe.fog(id));
        out.writeFloat(-1);
        out.writeByte(1);
        out.writeByte(slot);
        return DimensionLogin.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())))
                .bind(new WorldgenLayout(Map.of(id,entry)));
    }
}

package distribution;

import java.io.*;
import java.util.List;
import java.util.Map;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionDefinition;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionMigration;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.*;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.PlayerTravel;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.WorldgenLayout;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;

/** Kept separate from the removable dimension mod so both classic passes have no registration. */
public final class Observer implements ModInitializer {
    static final String PASS = System.getProperty("distribution.pass");
    static final boolean EXTENDED = PASS.equals("create") || PASS.equals("upgrade") || PASS.equals("reopen") || PASS.equals("convert") || PASS.equals("migrated");
    static volatile boolean verified;

    static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }

    public void onInitialize() {
        var loader = Loader.getInstance();
        check(loader.isDevelopmentEnvironment()==Boolean.getBoolean("distribution.dev"),"runtime mode");
        boolean client = loader.getEnvironmentType()==EnvType.CLIENT;
        if (client) Client.install();
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,event -> {
            try {
                check(loader.hasMod("terrain_extension")==EXTENDED,"extension discovery");
                verify(event.getServer());
                verified = true;
                if (!client) pass();
            } catch (Throwable error) {
                error.printStackTrace();
                event.getServer().initiateShutdown();
            } finally {
                if (!client) event.getServer().initiateShutdown();
            }
        });
    }

    static void pass() {
        try {
            Files.writeString(Path.of(PASS+".passed"),Loader.class.getProtectionDomain().getCodeSource().getLocation()
                    +"\n"+System.getProperty("java.version")+"\n");
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static DimensionMigration migration(int minY,int height) throws IOException {
        var data = Loader.getInstance().getModContainer("terrain_extension").orElseThrow().findPath("data").orElseThrow();
        var override = Path.of("height-update");
        var types = Files.createDirectories(override.resolve("test/dimension_type"));
        var json = Files.readString(data.resolve("test/dimension_type/noise.json"));
        Files.writeString(types.resolve("noise.json"),json.replace("256",Integer.toString(height)).replace("\"min_y\": 0","\"min_y\": "+minY));
        var settings = new DimensionDefinition.Settings(0,Map.of(Identifier.parse("test:cave"),Identifier.parse("plains")));
        return new DimensionMigration(DimensionDefinition.capture(Identifier.parse("test:noise"),settings,List.of(
                new WorldgenPacks.Pack("base",data,0),new WorldgenPacks.Pack("height",override,1))));
    }

    private static void convert() throws IOException {
        var source = Path.of("extended");
        var target = Path.of("migrated");
        var region = source.resolve("dimensions/test/noise/region/r.0.0.mca");
        var before = Files.readAllBytes(region);
        var manifest = Files.readString(source.resolve("fish-dimensions.tsv"));
        try {
            migration(0,128).copy(source,target);
            throw new AssertionError("discarded glowstone at Y=255");
        } catch (IOException expected) {
            check(expected.getMessage().contains("discard block") && Files.notExists(target),"unsafe crop "+expected);
        }
        var report = migration(-32,320).copy(source,target);
        check(report.chunks()>0 && report.after().minY()==-32,"migration report");
        check(java.util.Arrays.equals(before,Files.readAllBytes(region))
                && manifest.equals(Files.readString(source.resolve("fish-dimensions.tsv"))),"migration mutated source");
    }

    private static void verify(MinecraftServer server) throws Exception {
        if (PASS.equals("convert")) { convert(); return; }
        boolean offline = PASS.equals("offline") || PASS.equals("preserved");
        check(server.worldServers.length==(offline ? 5 : EXTENDED ? 7 : 4),"world count");
        if (!EXTENDED && !offline) {
            check(Dimensions.layout()==null,"unexpected dimension session");
            var world = server.worldServerForDimension(0);
            if (PASS.equals("classic")) world.setBlock(1040,200,1056,Block.glowStone.blockID,0,0);
            check(world.getBlockId(1040,200,1056)==Block.glowStone.blockID,"classic marker");
            world.saveAllChunks(true,null);
            return;
        }
        var layout = Dimensions.layout();
        check(layout.server()==server && layout.entries().size()==3,"stale or missing dimensions");
        var markers = Identifier.parse("test:markers");
        var noise = Identifier.parse("test:noise");
        check(layout.entries().get(markers).id()==2 && layout.entries().get(noise).id()==3,"stable IDs");
        var platform = Identifier.parse("test:platform");
        check(layout.entries().get(platform).id()==4 && layout.status(platform)==
                (offline ? Dimensions.Status.OFFLINE : Dimensions.Status.ACTIVE),"custom codec lifecycle");
        check(layout.status(noise)==Dimensions.Status.ACTIVE,"saved noise generator");
        if (offline) {
            var missing = org.moddedmite.fishloader.builtin.highway.game.serialization.WorldPreview.open(layout.directory()).missing();
            check(missing.size()==2 && missing.stream().allMatch(group -> group.keys().equals(List.of("test:ore"))),
                    "missing keys lost on resave "+missing);
            check(layout.status(markers)==Dimensions.Status.OFFLINE && Dimensions.provider(2)==null,"offline provider");
            check(WorldgenLayout.snapshot().dimensions().keySet().equals(java.util.Set.of(3)),"offline on wire");
            var home = server.worldServerForDimension(0);
            var player = new ServerPlayer(server,home,"Stranded",new ItemInWorldManager(home));
            player.travelToDimension(2);
            check(player.dimension==0 && player.worldObj==home,"offline portal");
            player.dimension = 2;
            player.setPosition(3.5,-31,4.5);
            var mounted = new NBTTagCompound();
            mounted.setCompoundTag("Riding",new NBTTagCompound());
            check(!PlayerTravel.recover(layout,player,mounted) && player.dimension==2,"retain mount");
            check(PlayerTravel.recover(layout,player,null) && player.dimension==0 && player.worldObj==home,"player fallback");
            try (var records = Files.list(layout.directory().resolve("fish-player-recovery"))) {
                var origin = Files.readString(records.findFirst().orElseThrow());
                check(origin.contains("Stranded") && origin.contains("test:markers") && origin.contains("-31.0"),"saved origin");
            }
            var saved = server.worldServerForDimension(3);
            saved.getChunkFromChunkCoords(20,20);
            check(saved.getBlockId(323,127,324)==Block.stone.blockID,"new terrain without mod");
        } else check(layout.status(markers)==Dimensions.Status.ACTIVE,"restored markers");
        if (!layout.entries().get(platform).history().isEmpty()) {
            var entry = layout.entries().get(platform);
            check(entry.layout().generationVersion()==2 && entry.history().size()==1,"upgrade history");
            if (!offline) {
                var world = server.worldServerForDimension(4);
                var old = world.getChunkFromChunkCoords(0,0);
                var fresh = world.getChunkFromChunkCoords(12,0);
                check(old.getBlockID(3,127,4)==Block.stone.blockID && old.getBlockID(3,120,4)==0,"original terrain");
                check(fresh.getBlockID(3,120,4)==Block.stone.blockID && fresh.getBlockID(3,127,4)==0,"new terrain");
                check(org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.of(old).generation.equals(entry.history().getFirst()),"old generation");
                check(org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.of(fresh).generation.equals(entry.layout().identity()),"new generation");
                if (PASS.equals("upgrade")) world.setBlock(7,200,8,Block.stone.blockID,0,0);
                check(old.getBlockID(7,200,8)==Block.stone.blockID,"resaved original chunk");
            }
        } else check(!PASS.equals("upgrade") && !offline,"upgrade missing");
        for (var id : layout.ids()) {
            var world = server.worldServerForDimension(id);
            boolean sky = layout.keys().get(id).toString().equals("test:markers");
            check(world.hasSkylight()==sky,"skylight");
            var chunk = world.getChunkFromChunkCoords(0,0);
            if (id==2 && Loader.getInstance().getEnvironmentType()==EnvType.SERVER) {
                var ore = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Identifier.parse("test:ore"));
                if (PASS.equals("create")) check(world.setBlock(6,205,7,ore.blockID,0,0),"save ore");
                check(world.getBlockId(6,205,7)==ore.blockID,"missing block restored");
            }
            if (id==3 && PASS.equals("migrated")) {
                var data = org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.of(chunk);
                check(data.storageVersion==3 && data.heights.minY()==-32 && data.heights.height()==320,"converted geometry");
                check(world.getBlockId(3,-32,4)==0 && world.getBlockId(3,287,4)==0,"new air sections");
                check(data.light(false,7,255,8)==15,"recomputed light");
            }
            for (int y : sky ? new int[]{-64,-1,0,255,256,319} : new int[]{127})
                check(world.getBlockId(3,y,4)==Block.stone.blockID,"terrain "+id+" "+y);
            if (id==4) check(world.getBlockId(3,126,4)==0,"custom generator");
            if (!sky) check(world.getBlockId(3,128,4)==0,"noise ceiling");
            int y = sky ? 318 : 255;
            if (PASS.equals("create")) {
                check(world.getBlockId(7,y,8)==0,"previous save leaked");
                check(world.setBlock(7,y,8,Block.glowStone.blockID,0,0),"write");
            }
            check(world.getBlockId(7,y,8)==Block.glowStone.blockID,"reopen "+id);
            world.saveAllChunks(true,null);
        }
    }
}

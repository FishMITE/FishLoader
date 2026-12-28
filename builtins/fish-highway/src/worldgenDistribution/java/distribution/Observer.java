package distribution;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.*;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;

/** Kept separate from the removable dimension mod so both classic passes have no registration. */
public final class Observer implements ModInitializer {
    static final String PASS = System.getProperty("distribution.pass");
    static final boolean EXTENDED = PASS.equals("create") || PASS.equals("reopen");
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

    private static void verify(MinecraftServer server) throws Exception {
        check(server.worldServers.length==(EXTENDED ? 6 : 4),"world count");
        if (!EXTENDED) {
            check(Dimensions.layout()==null,"unexpected dimension session");
            var world = server.worldServerForDimension(0);
            if (PASS.equals("classic")) world.setBlock(1040,200,1056,Block.glowStone.blockID,0,0);
            check(world.getBlockId(1040,200,1056)==Block.glowStone.blockID,"classic marker");
            world.saveAllChunks(true,null);
            return;
        }
        var layout = Dimensions.layout();
        check(layout.server()==server && layout.ids().size()==2,"stale or missing dimensions");
        for (var id : layout.ids()) {
            var world = server.worldServerForDimension(id);
            boolean sky = layout.keys().get(id).toString().equals("test:markers");
            check(world.hasSkylight()==sky,"skylight");
            world.getChunkFromChunkCoords(0,0);
            for (int y : sky ? new int[]{-64,-1,0,255,256,319} : new int[]{127})
                check(world.getBlockId(3,y,4)==Block.stone.blockID,"terrain "+id+" "+y);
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

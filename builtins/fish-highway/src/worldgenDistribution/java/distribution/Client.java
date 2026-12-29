package distribution;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.PlayerTravel;
import java.util.concurrent.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;

final class Client {
    private static boolean launched, done, switched;
    private static volatile CountDownLatch stopped = new CountDownLatch(1);
    private static final boolean TRAVEL = Observer.PASS.equals("reopen");
    private static volatile int seen;
    private static int moved;
    private static PlayerTravel.TravelTask task;

    private static void travel(ServerTickEvent.Post event) {
        var players = event.getServer().getConfigurationManager().playerEntityList;
        if (!Observer.verified || players.size()!=1 || moved>=2 || moved!=seen) return;
        var player = (ServerPlayer)players.getFirst();
        // The fixture spawns under water. A queued transfer leaves the player there while loading.
        if (moved==0) player.setAir(300);
        var key = Identifier.parse(moved==0 ? "test:markers" : "test:noise");
        if (task==null) {
            task = PlayerTravel.teleport(player,key,new PlayerTravel.Position(6.5,moved==0 ? 0 : 128,8.5),
                    (p,id) -> true);
            if (task.result().isEmpty()) System.out.println("Preparing "+key);
        }
        if (task.result().isEmpty()) return;
        var result=task.result().get();
        task=null;
        if (result==PlayerTravel.Result.MOVED) moved++;
        else if (result!=PlayerTravel.Result.DENIED) throw new AssertionError(key+" "+result);
    }

    private static boolean received(Minecraft mc) {
        if (seen==2) return true;
        if (!(mc.theWorld.provider instanceof Dimensions.Provider provider)) return false;
        boolean markers = seen==0;
        if (!provider.key.toString().equals(markers ? "test:markers" : "test:noise")) return false;
        var chunk = Dimensions.getChunkNow(mc.theWorld,0,0);
        int y = markers ? 318 : 255;
        if (chunk==null || chunk.getBlockID(7,y,8)!=Block.glowStone.blockID) return false;
        var renderer = mc.renderGlobal.getWorldRendererFor(7,y,8);
        if (renderer==null || renderer.worldObj!=mc.theWorld || !renderer.isRenderingCoords(7,y,8)) return false;
        System.out.println("Received saved marker and renderer "+provider.key+" Y="+y);
        seen++;
        return false;
    }

    static void install() {
        if (TRAVEL) NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class,Client::travel);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class,
                event -> stopped.countDown());
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class,event -> {
            var mc = Minecraft.getMinecraft();
            if (!launched && mc.currentScreen!=null && mc.theWorld==null) {
                launched = true;
                String name = switched ? "alternate" : Observer.EXTENDED ? "extended" : "classic";
                var settings = new WorldSettings(196,EnumGameType.getByName("survival"),true,false,WorldType.worldTypes[2],false);
                mc.launchIntegratedServer(name,name,settings);
            }
            if (!done && Observer.verified && mc.theWorld!=null && mc.thePlayer!=null) {
                if (TRAVEL && !received(mc)) return;
                done = true;
                mc.theWorld.sendQuittingDisconnectingPacket();
                // R196 can still dereference the player later in this tick. Leave world teardown to shutdown.
                try {
                    Observer.check(stopped.await(30,TimeUnit.SECONDS),"integrated save did not finish");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interrupted);
                }
                if (!switched && Observer.PASS.equals("create")) {
                    mc.loadWorld(null);
                    mc.displayGuiScreen(new GuiMainMenu());
                    switched = true;
                    Observer.verified = false;
                    stopped = new CountDownLatch(1);
                    launched = done = false;
                    return;
                }
                Observer.pass();
                mc.shutdown();
            }
        });
    }
}

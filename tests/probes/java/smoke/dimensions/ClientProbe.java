package smoke.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.dimensions.game.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Minecraft.class)
public class ClientProbe {
    private int stage;
    private boolean sent;
    @Inject(method="runTick",at=@At("RETURN"))
    private void checkJoin(CallbackInfo ci) throws java.io.IOException {
        var mc = (Minecraft)(Object)this;
        if (mc.theWorld==null || mc.thePlayer==null || stage>4) return;
        if (!sent) {
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new smoke.DimensionLive.Echo(313));
            sent = true;
        }
        if (!smoke.HudLive.received || !smoke.HudLive.large) return;
        if (!smoke.HudLive.checkCommands(mc.getNetHandler())) return;
        var dir = java.nio.file.Path.of(System.getProperty("probe.liveDir"));
        if (Boolean.getBoolean("probe.observer")) {
            if (mc.theWorld.getDimensionId()!=3) throw new AssertionError("Observer moved");
            if (mc.theWorld.getBlockId(11,160,8)!=Block.brick.blockID) {
                if (stage>0) throw new AssertionError("Observer chunk changed");
                return;
            }
            if (mc.thePlayer.getExistingData(smoke.DimensionLive.PRIVATE).orElse(0) != 17
                    || mc.theWorld.getSessionData().getExistingData(smoke.DimensionLive.MARKER).orElse(0) != 91
                    || mc.theWorld.getExistingData(smoke.DimensionLive.MARKER).orElse(0) != 53
                    || mc.theWorld.getChunkFromChunkCoords(0,0).getExistingData(smoke.DimensionLive.MARKER).orElse(0) != 62)
                return;
            boolean visible = mc.theWorld.getPlayerEntityByName("LampProbe")!=null;
            if (stage==0) {
                java.nio.file.Files.createFile(dir.resolve("observer-ready"));
                stage++;
            } else if (stage==1 && visible) {
                var remote = mc.theWorld.getPlayerEntityByName("LampProbe");
                if (remote.hasData(smoke.DimensionLive.PRIVATE)) throw new AssertionError("Private attachment leaked");
                if (remote.getEntityAttribute(smoke.DimensionLive.GUARD.get()).getAttributeValue() != 7
                        || mc.thePlayer.getEntityAttribute(smoke.DimensionLive.GUARD.get()).getAttributeValue() != 7) return;
                if (remote.getExistingData(smoke.DimensionLive.MARKER).orElse(0) != 29) return;
                java.nio.file.Files.createFile(dir.resolve("together"));
                stage++;
            } else if (stage==2 && !visible && java.nio.file.Files.exists(dir.resolve("seen-1"))) {
                if (mc.theWorld.getBlockId(4,160,4)==Block.stone.blockID) throw new AssertionError("Ridge leaked");
                java.nio.file.Files.createFile(dir.resolve("separated"));
                stage++;
            } else if (stage==3 && visible) {
                java.nio.file.Files.createFile(dir.resolve("reunited"));
                smoke.HudLive.checkRoutes(true);
                System.out.println("Isolation verified");
                stage = 5;
                mc.theWorld.sendQuittingDisconnectingPacket();
                mc.shutdown();
            }
            return;
        }
        if (java.nio.file.Files.exists(dir.resolve("missing"))) {
            if (!java.nio.file.Files.exists(dir.resolve("recover")) || mc.theWorld.getDimensionId()!=0)
                throw new AssertionError("Unexpected recovery");
            var item = mc.thePlayer.inventory.getInventorySlotContents(5);
            if (item==null || item.stackSize!=3) return;
            var token = mc.thePlayer.inventory.getInventorySlotContents(6);
            if (token == null || token.stackSize != 2 || token.getItem() != smoke.DimensionLive.TOKEN.get()) return;
            System.out.println("Recovery verified");
            stage = 5;
            mc.theWorld.sendQuittingDisconnectingPacket();
            mc.shutdown();
            return;
        }
        boolean restart = java.nio.file.Files.exists(dir.resolve("restart"));
        int current = restart ? 3+stage : stage;
        int id = new int[]{3,4,0,3,0}[current];
        if (mc.theWorld.getDimensionId()!=id || mc.thePlayer.dimension!=id) return;
        int x = id==4 ? 4 : 8;
        int z = x;
        if (current==2) {
            String[] spawn = java.nio.file.Files.readString(dir.resolve("spawn")).split(" ");
            x = Integer.parseInt(spawn[0]);
            z = Integer.parseInt(spawn[1]);
        }
        int marker = id==4 ? Block.stone.blockID : id==3 ? Block.brick.blockID : Block.planks.blockID;
        if (current<4 && mc.theWorld.getBlockId(x,160,z)!=marker) return;
        var table = ((DimensionLogin.Access)(Object)mc.getNetHandler()).dimensions$table();
        var ids = new net.minecraft.client.multiplayer.ClientSuggestionContext(mc.getNetHandler(), mc).dimensionIds();
        if (!ids.contains(net.minecraft.resources.Identifier.parse("probe:ridge"))
                || !ids.contains(net.minecraft.resources.Identifier.parse("probe:basin")))
            throw new AssertionError("Missing custom dimension completions " + ids);
        if (!((Dimensions.Provider)table.provider(4)).key.toString().equals("probe:ridge")
                || mc.theWorld.getTotalWorldTime()<=0 || !mc.theWorld.hasSkylight()) throw new AssertionError();
        var provider = mc.theWorld.provider;
        if (id==4) {
            if (!provider.isSurfaceWorld() || provider.calculateCelestialAngle(0,0)!=0.5f
                    || provider.calculateCelestialAngle(12000,0)!=0.5f || provider.lightBrightnessTable[0]<0.35f
                    || Math.abs(mc.theWorld.getSkyColor(mc.thePlayer,0).xCoord-48/255.0)>1e-5
                    || Math.abs(provider.getFogColor(0,0,mc.thePlayer).xCoord-32/255.0)>1e-5)
                throw new AssertionError("Ridge environment");
        } else if (provider.isSurfaceWorld()!=(id==0) || provider.lightBrightnessTable[0]>=0.35f
                || provider.calculateCelestialAngle(0,0)==provider.calculateCelestialAngle(12000,0))
            throw new AssertionError("Environment leaked into "+id);
        if (current==1 && mc.theWorld.getPlayerEntityByName("BasinProbe")!=null)
            throw new AssertionError("Observer leaked");
        if (!restart && current==3 && mc.theWorld.getPlayerEntityByName("BasinProbe")==null
                && !java.nio.file.Files.exists(dir.resolve("reunited"))) return;
        System.out.println("Client saw stage "+current);
        if (current!=(restart ? 4 : 3)) {
            java.nio.file.Files.createFile(dir.resolve("seen-"+current));
            stage++;
            return;
        }
        stage = 5;
        if (!restart) smoke.HudLive.checkRoutes(false);
        var session = org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession.of(mc.getNetHandler().getNetManager());
        mc.theWorld.sendQuittingDisconnectingPacket();
        session.close();
        smoke.DimensionLive.verifyConfigClosed();
        System.out.println("Dimension login verified");
        mc.shutdown();
    }
}

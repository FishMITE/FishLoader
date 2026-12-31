package example;

import java.io.*;
import static example.LiveStage.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import net.minecraft.*;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.neoforged.neoforge.common.extensions.ILevelExtension;
import java.nio.file.Path;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;

final class LiveClient {
    private static void checkProbe(net.minecraft.World world) {
        if (world.calculateSkylightSubtracted(1) != 11) throw new AssertionError("World ignored sky darkness");
        var probe = new net.minecraft.world.attribute.EnvironmentAttributeProbe();
        probe.tick(world, new net.minecraft.world.phys.Vec3(0, 64, 0));
        float angle = probe.getValue(EnvironmentAttributes.SUN_ANGLE, 1);
        probe.tick(world, new net.minecraft.world.phys.Vec3(-1, 64, -1));
        if (Math.abs(angle - 180) > .01f || Math.abs(probe.getValue(EnvironmentAttributes.SUN_ANGLE, .5f) - 180) > .01f)
            throw new AssertionError("Paused probe sun " + angle);
        probe.reset();
        if (probe.getValue(EnvironmentAttributes.SUN_ANGLE, 1) != 0) throw new AssertionError("Stale probe");
    }

    private LiveStage stage = Boolean.getBoolean("probe.reconnect") ? REJOIN : JOIN;
    private int ticks, actions;
    private volatile int tagRevision;
    private int configurationEvents;
    private int sent;
    private boolean started;
    private Thread clientThread, closingServer;
    private static final boolean INTEGRATED = Boolean.getBoolean("probe.integrated");

    private void tags(net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived event) {
        var type = net.minecraft.core.registries.Registries.DAMAGE_TYPE;
        var key = net.minecraft.tags.TagKey.create(type, net.minecraft.resources.Identifier.parse("test:live"));
        var registry = event.getRegistries().lookupOrThrow(type);
        var fire = registry.getOrThrow(net.minecraft.world.damagesource.DamageTypes.IN_FIRE);
        var drown = registry.getOrThrow(net.minecraft.world.damagesource.DamageTypes.DROWN);
        var set = registry.getOrThrow(key);
        boolean rejoin = Boolean.getBoolean("probe.reconnect");
        boolean burning = rejoin || tagRevision != 1;
        if (configurationEvents != 1 || event.shouldUpdateStaticData() == INTEGRATED
                || clientThread != Thread.currentThread() || set.size() != 1 || set.get(0) != (burning ? fire : drown)
                || fire.is(key) != burning || drown.is(key) == burning) throw new AssertionError("Bad tag revision " + tagRevision);
        try { Files.writeString(Path.of("tags-" + (rejoin ? "rejoin" : tagRevision)), set.get(0).unwrapKey().orElseThrow().identifier().toString()); }
        catch (IOException error) { throw new UncheckedIOException(error); }
        tagRevision++;
    }
    private WorldClient previous;
    private Chunk home;
    private boolean returning;
    private int lastColumn;
    private int lastSection = -5;

    private boolean ascend(Minecraft mc,Chunk chunk) {
        var player = mc.thePlayer;
        int x = (int)Math.floor(player.posX);
        if (!player.capabilities.allowFlying || chunk.getBlockID(x,-1,8)!=0 || chunk.getBlockID(x,317,8)!=0) return false;
        if (!player.capabilities.isFlying) {
            player.capabilities.isFlying = true;
            player.sendPlayerAbilities();
        }
        int y = (int)Math.floor(player.getFootPosY());
        int section = y>>4;
        if (section!=lastSection) {
            var mesh = mc.renderGlobal.getWorldRendererFor(x,y,8);
            if (section!=lastSection+1 || mesh==null || mesh.worldObj!=mc.theWorld || !mesh.isRenderingCoords(x,y,8))
                throw new AssertionError("Missing renderer at "+y+" after section "+lastSection);
            lastSection = section;
            System.out.println("Ascent section "+section+" Y="+y);
        }
        double dy = 318-player.getFootPosY();
        player.motionX = player.motionZ = 0;
        player.motionY = Math.clamp(dy,-1,1);
        return lastSection==19 && Math.abs(dy)<.01 && !player.onGround;
    }

    private boolean fly(WorldClient world,EntityClientPlayerMP player) {
        if (!player.capabilities.allowFlying) return false;
        if (stage==RETURN_FLIGHT && !returning) {
            var far = Dimensions.getChunkNow(world,FAR,0);
            if (far==null || far.getBlockID(7,256,10)!=Block.oreGold.blockID) return false;
            returning = true;
        }
        if (!player.capabilities.isFlying) {
            player.capabilities.isFlying = true;
            player.sendPlayerAbilities();
        }
        int cx = (int)Math.floor(player.posX)>>4;
        if (cx!=lastColumn) {
            if (cx!=lastColumn+(returning ? 1 : -1) || Dimensions.getChunkNow(world,cx,0)==null)
                throw new AssertionError("Unexpected flight column "+lastColumn+" -> "+cx);
            lastColumn = cx;
            System.out.println("Flight column "+cx+" Y="+player.getFootPosY());
        }
        // Drive velocity only. Host physics, movement packets and watch changes run normally.
        double dx = (returning ? HOME_X : FAR_X)-player.posX, dy = 24-player.getFootPosY();
        player.motionY = Math.clamp(dy,-.35,.35);
        double step = Math.clamp(dx,-.75,.75);
        int next = (int)Math.floor(player.posX+step)>>4;
        player.motionX = Dimensions.getChunkNow(world,next,0)==null ? 0 : step;
        player.motionZ = 0;
        return Math.abs(dx)<.01 && Math.abs(dy)<.01 && !player.onGround
                && Dimensions.getChunkNow(world,returning ? FAR : 0,0)==null;
    }

    static void install() {
        var test = new LiveClient();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> test.clientThread = Thread.currentThread());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent.class, event -> {
            if (event.getUpdateCause() != net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent.UpdateCause.CLIENT_PACKET_RECEIVED)
                return;
            if (event.shouldUpdateStaticData() == INTEGRATED || test.clientThread != Thread.currentThread()
                    || test.tagRevision != 0 || ++test.configurationEvents != 1)
                throw new AssertionError("Unexpected client defaults event");
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived.class, test::tags);
        if (INTEGRATED) {
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStartedEvent.class, event -> {
                ActivityTimelineHostTest.pauseOverworld(event.getServer().worldServerForDimension(0));
                reloadTag(0);
            });
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, event -> {
                if (test.tagRevision == test.sent + 1 && test.sent < 2) {
                    reloadTag(++test.sent);
                }
            });
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class,e -> {
            try { test.tick(); }
            catch (IOException ex) { throw new UncheckedIOException(ex); }
        });
    }

    private static void reloadTag(int revision) {
        try {
            writeTag(revision);
            org.moddedmite.fishloader.builtin.highway.api.diagnostics.ReloadDiagnostics.of(Packet.class).execute("run", "");
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    private static void writeTag(int revision) throws IOException {
        var file = Path.of("MITE/saves/1.6.4/TagTest/datapacks/live_tags/data/test/tags/damage_type/live.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"values\":[\"minecraft:" + (revision == 1 ? "drown" : "in_fire") + "\"]}");
    }

    private void tick() throws IOException {
        var mc = Minecraft.getMinecraft();
        if (INTEGRATED) {
            if (!started && mc.currentScreen != null) {
                started = true;
                mc.launchIntegratedServer("TagTest", "TagTest",
                        new WorldSettings(196L, EnumGameType.SURVIVAL, true, false, WorldType.DEFAULT, false));
            } else if (closingServer != null) {
                if (!closingServer.isAlive()) {
                    Files.writeString(Path.of("tags-passed"), "login and two integrated updates");
                    mc.shutdown();
                }
            } else if (tagRevision == 3 && mc.theWorld != null && mc.thePlayer != null) {
                var system = ((ILevelExtension)(Object)mc.theWorld).environmentAttributes();
                float light = system.getDimensionValue(EnvironmentAttributes.SKY_LIGHT_LEVEL);
                if (Math.abs(light - 4f) <= .001f) checkProbe(mc.theWorld);
                if (Math.abs(light - 4f) > .001f) {
                    if (++ticks > 100) throw new AssertionError("Missing paused server clock, sky light " + light);
                    return;
                }
                var pos = new net.minecraft.core.BlockPos(0,64,0);
                if (!system.getValue(EnvironmentAttributes.CAN_PILLAGER_PATROL_SPAWN, pos))
                    throw new AssertionError("Server-only early_game track leaked into client");
                System.out.println("Verified client environment after reload, sky light " + light);
                var active = (net.neoforged.neoforge.common.extensions.ILivingEntityExtension)(Object)mc.thePlayer;
                var type = MobEffectHostTest.pulse;
                var effect = new net.minecraft.world.effect.MobEffectInstance(type, 40000, 255, true, false, false);
                int playerId = mc.thePlayer.entityId;
                mc.getNetHandler().handleEntityEffect(new Packet41EntityEffect(playerId, effect));
                if (!effect.equals(active.getEffect(type)) || active.getEffect(type).showIcon()) throw new AssertionError("Signed effect amplifier");
                mc.getNetHandler().handleEntityEffect(new Packet41EntityEffect(playerId, effect.setAmplifier(0)));
                if (active.getEffect(type).getAmplifier() != 0) throw new AssertionError("Stale stronger effect");
                mc.getNetHandler().handleRemoveEntityEffect(new Packet42RemoveEntityEffect(playerId, effect));
                if (active.hasEffect(type)) throw new AssertionError("Effect removal");
                System.out.println("Verified client mob effect updates");
                closingServer = mc.getIntegratedServer().thread;
                mc.theWorld.sendQuittingDisconnectingPacket();
                mc.loadWorld(null);
                mc.displayGuiScreen(new GuiMainMenu());
            }
            return;
        }
        var world = mc.theWorld;
        if (world==null || mc.thePlayer==null) return;
        if (stage==DONE) {
            if (Files.exists(Path.of("../server/passed"))) {
                world.sendQuittingDisconnectingPacket();
                mc.shutdown();
            }
            return;
        }
        var player = mc.thePlayer;
        if (stage==REJOIN && player.getCommandSenderName().equals("GridOne") && !Boolean.getBoolean("probe.reconnect")) {
            if (Files.exists(Path.of("../server/disconnect"))) {
                world.sendQuittingDisconnectingPacket();
                mc.shutdown();
            }
            return;
        }
        var session = PayloadSession.of(player.sendQueue.getNetManager());
        Chunk chunk = null;
        if (stage==JOIN || stage==RETURNED) {
            if (world.getDimensionId()!=0) return;
            var environment = ((ILevelExtension)(Object)world).environmentAttributes();
            if (Math.abs(environment.getDimensionValue(EnvironmentAttributes.SKY_LIGHT_LEVEL) - 4f) > .001f) return;
            checkProbe(world);
            if (!environment.getValue(EnvironmentAttributes.CAN_PILLAGER_PATROL_SPAWN, new net.minecraft.core.BlockPos(0,64,0)))
                throw new AssertionError("Leaked server-only timeline track");
        } else {
            if (!(world.provider instanceof Dimensions.Provider provider)) return;
            if (!provider.key.toString().equals(stage==NO_SKY ? "test:noise" : "test:markers")) return;
            String name = player.getCommandSenderName();
            boolean pilot = name.equals("GridOne");
            if (stage.flight() && pilot && !fly(world,player)) return;
            chunk = Dimensions.getChunkNow(world,stage.column(name),0);
            if (chunk==null) return;
            if (stage==SNAPSHOT || stage==REJOIN || stage==NO_SKY || stage==RETURN_FLIGHT && pilot) {
                String peer = player.getCommandSenderName().equals("GridOne") ? "GridTwo" : "GridOne";
                if (world.getPlayerEntityByName(peer)==null) return;
            }
            if (stage==REJOIN && pilot && (Math.abs(player.posX-HOME_X)>.05 || Math.abs(player.getFootPosY())>.05))
                throw new AssertionError("Wrong restored position "+player.posX+" "+player.getFootPosY());
            if (stage==ASCENT && !ascend(mc,chunk)) return;
            if (stage==HARVESTED) home = chunk;
            if (stage==OUTBOUND && pilot) {
                if (chunk.getBlockID(3,319,4)!=Block.oreDiamond.blockID || chunk.getBlockID(3,-64,4)!=Block.cobblestone.blockID) return;
            } else if (stage==NO_SKY) {
                if (world.hasSkylight() || chunk.getBlockID(3,127,4)!=Block.stone.blockID) return;
            } else {
                if (chunk.getBlockID(3,319,4)!=Block.oreDiamond.blockID
                        || chunk.getBlockID(3,-64,4)!=(stage==SNAPSHOT || stage==REJOIN ? Block.cobblestone : Block.glowStone).blockID) return;
                if (stage!=SNAPSHOT && stage!=REJOIN && chunk.getBlockID(6,256,10)!=Block.stone.blockID) return;
                if (stage.flight() && !pilot && (chunk!=home || Dimensions.getChunkNow(world,FAR,0)!=null))
                    throw new AssertionError("Stationary watch changed");
                if (stage==RETURN_FLIGHT) {
                    if (chunk.getBlockID(7,256,10)!=Block.oreGold.blockID) return;
                    if (pilot && chunk==home) throw new AssertionError("Reused retired home");
                }
                if (stage==FLOOR || stage==TOP) {
                    int y = stage==FLOOR ? -63 : 318;
                    if (Math.abs(player.getFootPosY()-y)>.01 || !player.onGround) return;
                    if (stage==TOP && (chunk.getBlockID(6,317,8)!=Block.oreGold.blockID
                            || chunk.getBlockID(8,317,8)!=Block.oreGold.blockID
                            || chunk.getBlockID(6,-1,8)!=Block.stone.blockID
                            || chunk.getBlockID(8,-1,8)!=Block.stone.blockID)) return;
                }
                if (stage==PLACED || stage==HARVESTED) {
                    boolean placing = stage==PLACED;
                    if (player.getCommandSenderName().equals(placing ? "GridOne" : "GridTwo")) {
                        var held = player.getHeldItemStack();
                        if (held==null || held.itemID!=(placing ? Block.dirt.blockID : Item.shovelIron.itemID)) return;
                        var hit = player.getSelectedObject(1,false,false,null);
                        if (++actions==8) {
                            if (hit==null || hit.block_hit_x!=6 || hit.block_hit_z!=10 || hit.block_hit_y!=(placing ? -1 : 0))
                                throw new AssertionError("Unexpected target "+hit);
                            if (placing) session.useBlock(player,hit,false);
                            else session.dig(player,EnumSignal.digging_block_start,6,0,10,EnumFace.TOP);
                        }
                        if (!placing && actions==40) session.dig(player,EnumSignal.digging_block_complete,6,0,10,null);
                    }
                    if (chunk.getBlockID(6,0,10)!=(placing ? Block.dirt.blockID : 0)) return;
                }
            }
        }
        if (previous!=null && previous!=world && previous.provider instanceof Dimensions.Provider
                && Dimensions.getChunkNow(previous,0,0)!=null) throw new AssertionError("Retained old column");
        ticks++;
        if ((stage.flight() || stage==PLACED || stage==FLOOR || stage==TOP || stage==NO_SKY) && ticks==14) mc.take_screenshot_next_tick=true;
        if (ticks<24) return;
        ticks=actions=0;
        previous=world;
        String hash = chunk==null ? "" : LiveServer.digest(chunk,session.worldgenLayout().dimensions().get(world.getDimensionId()));
        hash += LiveServer.heldEvidence(stage,player);
        System.out.println("Verified stage "+stage+" dimension "+world.getDimensionId()+" Y="+player.getFootPosY()+" "+hash);
        var file = Files.writeString(Path.of("observed"),hash);
        Files.move(file,Path.of(stage.file()),StandardCopyOption.ATOMIC_MOVE);
        stage = stage.next();
    }
}

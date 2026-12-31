package example;

import java.io.*;
import static example.LiveStage.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.*;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenChunkData;

/** Local test barriers only. All level and block data must pass over the game connections. */
final class LiveServer {
    private final List<PlayerTravel.TravelTask> transfers = new ArrayList<>();
    private LiveStage stage = JOIN;
    private int tagRevision;

    private static void changeTags(int revision) throws IOException {
        var file = Path.of("world/datapacks/live_tags/data/test/tags/damage_type/live.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"values\":[\"minecraft:" + (revision == 1 ? "drown" : "in_fire") + "\"]}");
        org.moddedmite.fishloader.builtin.highway.api.diagnostics.ReloadDiagnostics.of(Packet.class).execute("run", "");
        var server = net.minecraft.server.MinecraftServer.getServer();
        var commands = server.getCommandManager();
        String prefix = "neoforge tags minecraft:damage_type ";
        String member = revision == 1 ? "minecraft:drown" : "minecraft:in_fire";
        if (commands.executeCommand(server, prefix + "list", true) < 1
                || commands.executeCommand(server, prefix + "get test:live", true) != 1
                || commands.executeCommand(server, prefix + "query " + member, true) < 1)
            throw new AssertionError("Tag command failed at revision " + revision);
    }
    private final Map<String,PlayerTravel.Position> home = new HashMap<>();

    static void install(Identifier markers,Identifier noise) {
        var test = new LiveServer();
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,e -> {
            ActivityTimelineHostTest.pauseOverworld(e.getServer().worldServerForDimension(0));
            try { changeTags(0); }
            catch (IOException error) { throw new UncheckedIOException(error); }
            signal("ready");
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class,e -> {
            try { test.tick(e,markers,noise); }
            catch (Exception | AssertionError ex) {
                ex.printStackTrace();
                test.stage = STOPPED;
                e.getServer().initiateShutdown();
            }
        });
    }

    private static void signal(String name) {
        try { Files.createFile(Path.of(name)); }
        catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    static String heldEvidence(LiveStage stage,EntityPlayer player) {
        boolean placing = stage==PLACED;
        if ((!placing && stage!=HARVESTED)
                || !player.getCommandSenderName().equals(placing ? "GridOne" : "GridTwo")) return "";
        var held = player.getHeldItemStack();
        if (held==null || held.itemID!=(placing ? Block.dirt.blockID : Item.shovelIron.itemID) || held.stackSize!=1)
            throw new AssertionError("Unexpected held stack after "+stage);
        return " held="+held.itemID+" count="+held.stackSize+" damage="+held.getItemDamage();
    }

    static String digest(Chunk chunk,WorldgenLayout.Entry entry) throws IOException {
        try {
            var sha = java.security.MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(WorldgenChunkData.encode(chunk,entry)));
        } catch (java.security.NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
    }

    private void tick(ServerTickEvent.Post event,Identifier markers,Identifier noise) throws IOException {
        for (var task : transfers) {
            if (task.result().isEmpty()) return;
            if (task.result().get()!=PlayerTravel.Result.MOVED) throw new AssertionError("Move "+task.result());
        }
        transfers.clear();
        var server = event.getServer();
        var players = server.getConfigurationManager().playerEntityList;
        if (stage==DONE && players.isEmpty()) {
            stage = stage.next();
            server.initiateShutdown();
        }
        if (stage==REJOIN && players.size()==1 && !Files.exists(Path.of("reconnect"))
                && ((ServerPlayer)players.getFirst()).getCommandSenderName().equals("GridTwo")) signal("reconnect");
        if (players.size()!=2 || stage==STOPPED || stage==DONE) return;
        for (Object value : players) {
            var player = (ServerPlayer)value;
            String name = player.getCommandSenderName();
            if (!Set.of("GridOne","GridTwo").contains(name)) return;
            var file = Path.of("..",name,stage.file());
            if (!Files.exists(file)) return;
            var session = PayloadSession.of(player.playerNetServerHandler.netManager);
            if (!session.canSwitchDimension(player.dimension,Dimensions.layout().ids().getFirst())) return;
            if ((stage==FLOOR || stage==TOP) && Math.abs(player.posY-(stage==FLOOR ? -63 : 318))>.01)
                throw new AssertionError("Player height "+player.posY);
            if (stage!=JOIN && stage!=RETURNED) {
                int cx = stage.column(name);
                if (!session.hasAppliedColumn(player.dimension,cx,0)) return;
                if (stage.flight()) {
                    int retired = cx==FAR ? 0 : FAR;
                    if (session.hasAppliedColumn(player.dimension,retired,0)
                            || player.getServerForPlayer().getPlayerManager().isPlayerWatchingChunk(player,retired,0))
                        throw new AssertionError(name+" retained column "+retired);
                    if (name.equals("GridOne") && (!player.capabilities.isFlying || player.onGround
                            || Math.abs(player.posX-(cx==FAR ? FAR_X : HOME_X))>.1 || Math.abs(player.posY-24)>.1))
                        throw new AssertionError("Flight "+player.posX+" "+player.posY);
                }
                var entry = session.worldgenLayout().dimensions().get(player.dimension);
                var digest = digest(Dimensions.getChunkNow(player.worldObj,cx,0),entry);
                var expected = digest + heldEvidence(stage,player);
                var actual = Files.readString(file);
                if (!actual.equals(expected)) throw new AssertionError(name+" "+stage+" expected "+expected+" got "+actual);
            }
        }
        if (stage == JOIN) {
            for (String name : List.of("GridOne", "GridTwo"))
                if (!Files.exists(Path.of("..", name, "tags-" + tagRevision))) return;
            if (tagRevision < 2) {
                changeTags(++tagRevision);
                return;
            }
            System.out.println("Both clients verified tag login and two updates");
        }
        if (stage == REJOIN && !Files.exists(Path.of("../GridOne/tags-rejoin"))) return;
        System.out.println("Both clients verified stage "+stage);
        if (stage==RETURNED) {
            stage = stage.next();
            signal("passed");
            return;
        }
        var world = ((ServerPlayer)players.getFirst()).worldObj;
        if (stage==SNAPSHOT) {
            signal("disconnect");
        } else if (stage==REJOIN) {
            if (!world.setBlock(3,-64,4,Block.glowStone.blockID,0,2)
                    || !world.setBlock(6,256,10,Block.stone.blockID,0,2)) throw new AssertionError("delta");
        } else if (stage==DELTA || stage==PLACED) {
            boolean placing = stage==DELTA;
            for (Object value : players) {
                var player = (ServerPlayer)value;
                if (!player.getCommandSenderName().equals(placing ? "GridOne" : "GridTwo")) continue;
                player.setHeldItemStack(placing ? new ItemStack(Block.dirt,2,0) : new ItemStack(Item.shovelIron,1,0));
                player.sendContainerToPlayer(player.inventoryContainer);
                player.playerNetServerHandler.setPlayerLocation(placing ? 6.5 : 8.5,0,8.5,placing ? 0 : 45,placing ? 39 : 12);
            }
        } else if (stage==HARVESTED) {
            var pilot = (ServerPlayer)world.getPlayerEntityByName("GridOne");
            pilot.capabilities.allowFlying = true;
            pilot.sendPlayerAbilities();
        } else if (stage==OUTBOUND) {
            // The pilot must pick up the new home state from a fresh FULL on return.
            if (!world.setBlock(7,256,10,Block.oreGold.blockID,0,2)
                    || !world.setBlock(FAR*16+7,256,10,Block.oreGold.blockID,0,2))
                throw new AssertionError("Flight markers");
        } else if (stage==FLOOR || stage==ASCENT) {
            boolean rising = stage==FLOOR;
            for (Object value : players) {
                var player = (ServerPlayer)value;
                int x = (int)Math.floor(player.posX);
                if (!rising && (!player.capabilities.isFlying || player.onGround || Math.abs(player.posY-318)>.05))
                    throw new AssertionError("Ascent position "+player.posY);
                if (!world.setBlock(x,-1,8,rising ? 0 : Block.stone.blockID,0,2)
                        || !world.setBlock(x,317,8,rising ? 0 : Block.oreGold.blockID,0,2))
                    throw new AssertionError("Flight shaft at "+x);
                player.capabilities.allowFlying = rising;
                player.capabilities.isFlying = false;
                player.sendPlayerAbilities();
            }
        } else if (stage==RETURN_FLIGHT) {
            for (Object value : players) {
                var player = (ServerPlayer)value;
                if (player.capabilities.allowFlying) {
                    player.capabilities.allowFlying = player.capabilities.isFlying = false;
                    player.sendPlayerAbilities();
                }
                player.playerNetServerHandler.setPlayerLocation(player.posX,-63,8.5,0,42);
            }
        } else for (Object value : List.copyOf(players)) {
            var player = (ServerPlayer)value;
            String name = player.getCommandSenderName();
            double x = name.equals("GridOne") ? 6.5 : 9.5;
            if (stage==JOIN) home.put(name,Objects.requireNonNull(PlayerTravel.spawn(server.worldServerForDimension(0))));
            var target = stage==JOIN ? markers : stage==TOP ? noise : PlayerTravel.OVERWORLD;
            var position = stage==NO_SKY ? home.get(name) : new PlayerTravel.Position(x,stage==JOIN ? 0 : 128,8.5);
            var result = stage==NO_SKY
                    ? PlayerTravel.teleportCommand(player,server.worldServerForDimension(0),position,()->true)
                    : PlayerTravel.teleport(player,target,position,(p,key)->true);
            transfers.add(result);
        }
        stage = stage.next();
    }
}

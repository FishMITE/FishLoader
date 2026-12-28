package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.util.Objects;
import java.io.IOException;
import java.nio.file.*;
import com.google.gson.JsonObject;
import java.util.function.BiPredicate;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Server thread only. The calling mod supplies its server-side access policy. */
public final class PlayerTravel {
    private PlayerTravel() {}
    public static final Identifier OVERWORLD = Identifier.parse("minecraft:overworld");
    public record Position(double x, double y, double z) {}
    public enum Result { MOVED, DENIED, UNKNOWN, SAME_WORLD, INVALID_PLAYER, BUSY, MOUNTED, OUTSIDE, UNSAFE, LOAD_FAILED }

    private record Move(ServerPlayer player, WorldServer from, WorldServer to, Position position) {}
    private static final ScopedValue<Move> MOVE = ScopedValue.newInstance();

    public static Result teleport(ServerPlayer player, Identifier key, Position position,
                                  BiPredicate<ServerPlayer,Identifier> allowed) {
        return move(player,key,Objects.requireNonNull(position),allowed);
    }

    /** Preserve fractional X/Z, then search vertically for the nearest safe floor. */
    public static Result scaled(ServerPlayer player, Identifier key, BiPredicate<ServerPlayer,Identifier> allowed) {
        return move(player,key,null,allowed);
    }

    private static double scale(Dimensions.Layout layout, int id) {
        if (id==0) return 1;
        double value = layout.factories().get(layout.keys().get(id)).coordinateScale();
        if (!(value>=1e-5 && value<=3e7)) throw new IllegalStateException("Invalid coordinate scale "+value);
        return value;
    }

    private static Result move(ServerPlayer player, Identifier key, Position target,
                               BiPredicate<ServerPlayer,Identifier> allowed) {
        var layout = Dimensions.layout();
        if (layout==null || layout.owner()!=Thread.currentThread() || MOVE.isBound()) return Result.BUSY;
        var manager = layout.server().getConfigurationManager();
        if (player==null || !manager.playerEntityList.contains(player) || !player.isEntityAlive()
                || player.playerNetServerHandler==null || player.playerNetServerHandler.isConnectionClosed()
                || player.isSleeping()) return Result.INVALID_PLAYER;
        if (!allowed.test(player,key)) return Result.DENIED;
        if (player.ridingEntity!=null || player.riddenByEntity!=null) return Result.MOUNTED;
        int source = player.dimension;
        if (source!=0 && !layout.keys().containsKey(source)) return Result.UNKNOWN;
        int id = OVERWORLD.equals(key) ? 0 : layout.ids().stream()
                .filter(i -> layout.keys().get(i).equals(key)).findFirst().orElse(-1);
        if (id<0) return Result.UNKNOWN;
        if (id==source) return Result.SAME_WORLD;
        if (id!=0 && !streaming(player,id)) return Result.DENIED;
        var from = layout.server().worldServerForDimension(source);
        var to = layout.server().worldServerForDimension(id);
        if (player.worldObj!=from || !from.playerEntities.contains(player)) return Result.INVALID_PLAYER;
        Position landing;
        try {
            boolean scaled = target==null;
            if (scaled) {
                double ratio = scale(layout,source)/scale(layout,id);
                target = new Position(player.posX*ratio,player.posY,player.posZ*ratio);
            }
            if (!inside(to,target)) return Result.OUTSIDE;
            landing = scaled ? nearest(to,target) : safe(to,target) ? target : null;
            if (landing==null) return Result.UNSAFE;
        } catch (RuntimeException e) {
            System.getLogger(PlayerTravel.class.getName()).log(System.Logger.Level.WARNING,"Preparing "+key,e);
            return Result.LOAD_FAILED;
        }
        return transfer(player, from, to, landing);
    }

    /** A command has already checked permissions. Use its exact position instead of finding a portal. */
    public static Result teleportCommand(ServerPlayer player, WorldServer to, Position target) {
        var layout = Dimensions.layout();
        if (layout == null || layout.owner() != Thread.currentThread() || MOVE.isBound()) return Result.BUSY;
        if (!(player.worldObj instanceof WorldServer from) || player.mcServer != layout.server()
                || !player.isEntityAlive() || player.isSleeping() || player.playerNetServerHandler == null
                || !layout.server().getConfigurationManager().playerEntityList.contains(player)
                || !from.playerEntities.contains(player)) return Result.INVALID_PLAYER;
        if (player.ridingEntity != null || player.riddenByEntity != null) return Result.MOUNTED;
        if (!inside(to, target)) return Result.OUTSIDE;
        return transfer(player, from, to, target);
    }

    private static boolean streaming(ServerPlayer player,int destination) {
        return PayloadSession.of(player.playerNetServerHandler.netManager).canSwitchDimension(player.dimension,destination);
    }

    public static boolean transferring(ServerPlayer player,int destination) {
        return MOVE.isBound() && MOVE.get().player==player && MOVE.get().to.getDimensionId()==destination;
    }

    private static Result transfer(ServerPlayer player, WorldServer from, WorldServer to, Position landing) {
        if (to.provider instanceof Dimensions.Provider && !streaming(player,to.getDimensionId())) return Result.DENIED;
        var manager = from.getMinecraftServer().getConfigurationManager();
        int id = to.provider.dimensionId;
        try {
            // PlayerManager.addPlayer synchronously opens the entire watch square.
            int radius = manager.getViewDistance();
            int cx = (int)Math.floor(landing.x)>>4, cz = (int)Math.floor(landing.z)>>4;
            for (int x=cx-radius;x<=cx+radius;x++) for (int z=cz-radius;z<=cz+radius;z++) {
                if (!to.isChunkWithinBlockDomain(x,z)) return Result.OUTSIDE;
                var chunk = to.theChunkProviderServer.loadChunk(x,z);
                if (chunk==null || chunk.isEmpty()) return Result.LOAD_FAILED;
            }
        } catch (RuntimeException e) {
            System.getLogger(PlayerTravel.class.getName()).log(System.Logger.Level.WARNING,"Loading dimension "+id,e);
            return Result.LOAD_FAILED;
        }
        if (player.playerNetServerHandler.isConnectionClosed()) return Result.INVALID_PLAYER;
        ScopedValue.where(MOVE, new Move(player, from, to, landing)).run(() -> manager.transferPlayerToDimension(player,id));
        return player.dimension == id && player.worldObj == to ? Result.MOVED : Result.DENIED;
    }

    private static final HeightRange CLASSIC = new HeightRange(0,256);

    private static HeightRange heights(WorldServer world) {
        return world.provider instanceof Dimensions.Provider provider ? provider.layout.physical() : CLASSIC;
    }

    private static boolean inside(WorldServer world, Position p) {
        var range = heights(world);
        return p.y>=range.minY()+1 && p.y<=range.endY()-2 && Math.abs(p.x)<29999872 && Math.abs(p.z)<29999872
                && world.isWithinBlockDomain((int)Math.floor(p.x-.3),(int)Math.floor(p.z-.3))
                && world.isWithinBlockDomain((int)Math.floor(p.x+.3),(int)Math.floor(p.z+.3));
    }

    private static boolean safe(WorldServer world, Position p) {
        if (p.y!=Math.floor(p.y)) return false;
        int y = (int)p.y;
        for (int x=(int)Math.floor(p.x-.3);x<=Math.floor(p.x+.3);x++)
            for (int z=(int)Math.floor(p.z-.3);z<=Math.floor(p.z+.3);z++) {
                if (!Block.isNormalCube(world.getBlockId(x,y-1,z)) || !world.isAirBlock(x,y,z)
                        || !world.isAirBlock(x,y+1,z)) return false;
            }
        return true;
    }

    private static Position nearest(WorldServer world, Position p) {
        int y = (int)Math.floor(p.y);
        var range = heights(world);
        for (int delta=0;delta<range.height()-2;delta++) {
            for (int sign : new int[]{1,-1}) {
                int candidate = y+sign*delta;
                if (candidate<range.minY()+1 || candidate>range.endY()-2) continue;
                var point = new Position(p.x,candidate,p.z);
                if (safe(world,point)) return point;
            }
        }
        return null;
    }

    /** Save the original position before moving a stranded player. Never auto-return to an old position. */
    public static boolean recover(Dimensions.Layout layout, ServerPlayer player, NBTTagCompound savedPlayer) throws IOException {
        int id = player.dimension;
        if (layout.owner()!=Thread.currentThread() || player.mcServer!=layout.server()
                || (id>=-2 && id<=1) || layout.keys().containsKey(id)) return false;
        var offline = layout.offline(id).orElse(null);
        if (offline==null && !player.getCommandSenderName().equals(System.getProperty("fish.dimensions.recoverPlayer")))
            return false;
        // R196 attaches the saved mount after setting the login world.
        if (player.ridingEntity!=null || player.riddenByEntity!=null || (savedPlayer!=null && savedPlayer.hasKey("Riding")))
            return false;
        var world = layout.server().worldServerForDimension(0);
        var p = spawn(world);
        if (p==null) return false;
        if (offline!=null) {
            layout.storage().checkSessionLock();
            var dir = layout.directory().resolve("fish-player-recovery");
            Files.createDirectories(dir);
            if (!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe recovery directory "+dir);
            var origin = new JsonObject();
            origin.addProperty("player",player.getCommandSenderName());
            origin.addProperty("dimension",offline.toString());
            origin.addProperty("id",player.dimension);
            origin.addProperty("x",player.posX);
            origin.addProperty("y",player.posY);
            origin.addProperty("z",player.posZ);
            var file = Files.createTempFile(dir,"origin-",".json");
            Files.writeString(file,origin.toString());
            System.getLogger(PlayerTravel.class.getName()).log(System.Logger.Level.WARNING,
                    "Returning "+player.getCommandSenderName()+" from "+offline+" to spawn. Origin saved in "+file);
        }
        player.dimension = 0;
        player.setWorld(world);
        player.setPosition(p.x(),p.y(),p.z());
        player.motionX = player.motionY = player.motionZ = 0;
        player.fallDistance = 0;
        return true;
    }

    public static Position spawn(WorldServer world) {
        var spawn = world.getSpawnPoint();
        for (int r=0;r<=16;r++) for (int dx=-r;dx<=r;dx++) for (int dz=-r;dz<=r;dz++) {
            if (Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            int x=spawn.posX+dx, z=spawn.posZ+dz;
            if (!world.isWithinBlockDomain(x,z)) continue;
            world.getChunkFromChunkCoords(x>>4,z>>4);
            var p = new Position(x+.5,world.getHeightValue(x,z),z+.5);
            if (inside(world,p) && safe(world,p)) return p;
        }
        return null;
    }

    public static boolean place(Entity entity, WorldServer from, WorldServer to) {
        if (!MOVE.isBound()) return false;
        var move = MOVE.get();
        if (move.player!=entity || move.from!=from || move.to!=to) return false;
        // Only close the menu once the travel event has accepted this move.
        if (move.player.openContainer != move.player.inventoryContainer) move.player.closeScreen();
        var p = move.position;
        entity.setWorld(to);
        entity.setLocationAndAngles(p.x,p.y,p.z,entity.rotationYaw,entity.rotationPitch);
        entity.fallDistance = 0;
        entity.motionX = entity.motionY = entity.motionZ = 0;
        move.player.loadedChunks.clear();
        if (!to.spawnEntityInWorld(entity)) throw new IllegalStateException("Could not attach player");
        to.updateEntityWithOptionalForce(entity,false);
        entity.onTransferToWorld();
        return true;
    }
}

package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BooleanSupplier;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.TerrainScheduler;
import org.moddedmite.fishloader.builtin.highway.game.events.JoinAdmission;
import java.io.IOException;
import java.nio.file.*;
import com.google.gson.JsonObject;
import java.util.function.BiPredicate;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import static org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.heights;

/** Server thread only. The calling mod supplies its server-side access policy. */
public final class PlayerTravel {
    private PlayerTravel() {}
    public static final Identifier OVERWORLD = Identifier.parse("minecraft:overworld");
    public record Position(double x, double y, double z) {}
    public enum Result { MOVED, DENIED, UNKNOWN, SAME_WORLD, INVALID_PLAYER, BUSY, MOUNTED, OUTSIDE, UNSAFE, LOAD_FAILED, CANCELLED, TIMEOUT, TRANSFER_FAILED }

    private record Move(ServerPlayer player, WorldServer from, WorldServer to, Position position) {}
    private static final ScopedValue<Move> MOVE = ScopedValue.newInstance();

    public static TravelTask teleport(ServerPlayer player, Identifier key, Position position,
                                  BiPredicate<ServerPlayer,Identifier> allowed) {
        return move(player,key,Objects.requireNonNull(position),allowed);
    }

    /** Preserve fractional X/Z, then search vertically for the nearest safe floor. */
    public static TravelTask scaled(ServerPlayer player, Identifier key, BiPredicate<ServerPlayer,Identifier> allowed) {
        return move(player,key,null,allowed);
    }

    private static double scale(Dimensions.Layout layout, int id) {
        if (id==0) return 1;
        double value = layout.factories().get(layout.keys().get(id)).coordinateScale();
        if (!(value>=1e-5 && value<=3e7)) throw new IllegalStateException("Invalid coordinate scale "+value);
        return value;
    }

    private static final Map<ServerPlayer,Job> pending = new IdentityHashMap<>();
    private static final ArrayDeque<Job> queue = new ArrayDeque<>();
    private static final Map<WorldServer,Map<Long,Integer>> holds = new IdentityHashMap<>();
    private static long clock;
    private static final System.Logger LOG = System.getLogger(PlayerTravel.class.getName());

    public static final class TravelTask {
        private final Thread owner = Thread.currentThread();
        private final CompletableFuture<Result> result = new CompletableFuture<>();
        private boolean cancelled, committing;
        private TravelTask() {}
        public CompletionStage<Result> completion() { return result.minimalCompletionStage(); }
        public Optional<Result> result() { return Optional.ofNullable(result.getNow(null)); }
        public boolean cancel() {
            if (Thread.currentThread()!=owner || committing || cancelled || result.isDone()) return false;
            cancelled = true;
            return true;
        }
    }

    private static TravelTask rejected(Result reason) {
        var task = new TravelTask();
        task.result.complete(reason);
        return task;
    }

    private static TravelTask move(ServerPlayer player, Identifier key, Position target,
                                   BiPredicate<ServerPlayer,Identifier> allowed) {
        var layout = Dimensions.layout();
        if (layout==null || layout.owner()!=Thread.currentThread() || MOVE.isBound()) return rejected(Result.BUSY);
        if (player==null) return rejected(Result.INVALID_PLAYER);
        int source = player.dimension;
        if (source!=0 && !layout.keys().containsKey(source)) return rejected(Result.UNKNOWN);
        int id = OVERWORLD.equals(key) ? 0 : layout.ids().stream()
                .filter(i -> layout.keys().get(i).equals(key)).findFirst().orElse(-1);
        if (id<0) return rejected(Result.UNKNOWN);
        boolean scaled = target==null;
        if (scaled) {
            double ratio = scale(layout,source)/scale(layout,id);
            target = new Position(player.posX*ratio,player.posY,player.posZ*ratio);
        }
        return submit(player,layout.server().worldServerForDimension(id),target,scaled,false,() -> allowed.test(player,key));
    }

    /** Command coordinates may be fractional or airborne. Recheck authority before switching. */
    public static TravelTask teleportCommand(ServerPlayer player, WorldServer to, Position target, BooleanSupplier allowed) {
        return submit(player,to,target,false,true,allowed);
    }

    private static TravelTask submit(ServerPlayer player, WorldServer to, Position target,
                                     boolean scaled, boolean exact, BooleanSupplier allowed) {
        var layout = Dimensions.layout();
        if (layout==null || layout.owner()!=Thread.currentThread() || MOVE.isBound() || pending.containsKey(player))
            return rejected(Result.BUSY);
        if (player==null || !(player.worldObj instanceof WorldServer from)) return rejected(Result.INVALID_PLAYER);
        if (from==to) return rejected(Result.SAME_WORLD);
        var job = new Job(layout,player,from,to,target,scaled,exact,allowed);
        var failure = job.validate();
        if (failure!=null) return rejected(failure);
        if (!inside(to,target)) return rejected(Result.OUTSIDE);
        // Match R196 PlayerManager.addPlayer's truncation, including negative fractional coordinates.
        int cx=(int)target.x>>4, cz=(int)target.z>>4;
        for (int r=0;r<=job.radius;r++) for (int x=cx-r;x<=cx+r;x++) for (int z=cz-r;z<=cz+r;z++) {
            if (Math.max(Math.abs(x-cx),Math.abs(z-cz))!=r) continue;
            if (!to.isChunkWithinBlockDomain(x,z)) return rejected(Result.OUTSIDE);
            job.columns.add(ChunkCoordIntPair.chunkXZ2Int(x,z));
        }
        if (!allowed.getAsBoolean()) return rejected(Result.DENIED);
        if (pending.putIfAbsent(player,job)!=null) return rejected(Result.BUSY);
        queue.add(job);
        return job.task;
    }

    public static boolean transferring(ServerPlayer player,int destination) {
        return MOVE.isBound() && MOVE.get().player==player && MOVE.get().to.getDimensionId()==destination;
    }

    public static boolean held(WorldServer world,long pos) {
        var refs = holds.get(world);
        return refs!=null && refs.containsKey(pos);
    }

    static void tick() {
        clock++;
        long start = System.nanoTime();
        for (int i=0;i<16 && !queue.isEmpty();i++) {
            var job = queue.remove();
            Result result;
            try { result = job.step(); }
            catch (RuntimeException failure) {
                LOG.log(System.Logger.Level.ERROR,"Travel to "+job.to.getDimensionId(),failure);
                result = job.task.committing ? Result.TRANSFER_FAILED : Result.LOAD_FAILED;
            }
            if (result==null) queue.add(job);
            else job.finish(result);
            if (System.nanoTime()-start>=4_000_000L) break;
        }
    }

    static void stop() {
        while (!queue.isEmpty()) queue.remove().finish(Result.CANCELLED);
    }

    private static final class Job {
        final TravelTask task = new TravelTask();
        final Dimensions.Layout layout;
        final ServerPlayer player;
        final NetServerHandler connection;
        final WorldServer from,to;
        final Position target;
        final boolean scaled, exact;
        final BooleanSupplier allowed;
        final int radius;
        final long deadline = clock+2400;
        final List<Long> columns = new ArrayList<>();
        int loaded;
        long coldNanos;
        int cold;
        TerrainScheduler.Subscription prefetch;

        Job(Dimensions.Layout layout,ServerPlayer player,WorldServer from,WorldServer to,
            Position target,boolean scaled,boolean exact,BooleanSupplier allowed) {
            this.layout=layout;
            this.player=player;
            this.connection=player.playerNetServerHandler;
            this.from=from;
            this.to=to;
            this.target=target;
            this.scaled=scaled;
            this.exact=exact;
            this.allowed=allowed;
            radius=layout.server().getConfigurationManager().getViewDistance();
        }

        Result validate() {
            if (task.cancelled) return Result.CANCELLED;
            if (clock>=deadline) return Result.TIMEOUT;
            var server = layout.server();
            if (Dimensions.layout()!=layout || player.mcServer!=server || connection==null ||
                    player.playerNetServerHandler!=connection || connection.isConnectionClosed() ||
                    player.worldObj!=from || player.dimension!=from.getDimensionId() ||
                    server.worldServerForDimension(player.dimension)!=from ||
                    server.worldServerForDimension(to.getDimensionId())!=to ||
                    !server.getConfigurationManager().playerEntityList.contains(player) ||
                    !from.playerEntities.contains(player) || !player.isEntityAlive() || player.isSleeping())
                return Result.INVALID_PLAYER;
            if (player.ridingEntity!=null || player.riddenByEntity!=null) return Result.MOUNTED;
            if (server.getConfigurationManager().getViewDistance()!=radius) return Result.BUSY;
            if ((to.provider instanceof Dimensions.Provider || from.provider instanceof Dimensions.Provider)
                    && !PayloadSession.of(connection.netManager).canSwitchDimension(player.dimension,to.getDimensionId()))
                return Result.DENIED;
            return null;
        }

        Result step() {
            var failure = validate();
            if (failure!=null) return failure;
            if (loaded==columns.size()) {
                if (!allowed.getAsBoolean()) return Result.DENIED;
                var landing = scaled ? nearest(to,target) : exact || safe(to,target) ? target : null;
                if (landing==null || !inside(to,landing)) return Result.UNSAFE;
                failure = validate();
                if (failure!=null) return failure;
                task.committing = true;
                return transfer(player,from,to,landing);
            }
            long pos = columns.get(loaded);
            int x=(int)pos, z=(int)(pos>>32);
            holds.computeIfAbsent(to,w -> new HashMap<>()).merge(pos,1,Integer::sum);
            loaded++;
            boolean missing = !to.theChunkProviderServer.chunkExists(x,z);
            long start = System.nanoTime();
            var chunk = to.theChunkProviderServer.loadChunk(x,z);
            if (missing) { cold++; coldNanos+=System.nanoTime()-start; }
            if (chunk==null || chunk.isEmpty()) return Result.LOAD_FAILED;
            if (prefetch!=null) prefetch.close();
            prefetch=null;
            if (loaded<columns.size()) {
                long next=columns.get(loaded);
                prefetch=Dimensions.prefetch().flatMap(p -> p.request(to,(int)next,(int)(next>>32))).orElse(null);
            }
            return null;
        }

        void finish(Result result) {
            pending.remove(player);
            if (prefetch!=null) prefetch.close();
            var refs=holds.get(to);
            for (int i=0;i<loaded;i++) {
                long pos=columns.get(i);
                if (refs.compute(pos,(k,n) -> n==1 ? null : n-1)!=null) continue;
                int x=(int)pos, z=(int)(pos>>32);
                try {
                    if (to.theChunkProviderServer.chunkExists(x,z) &&
                            !((ForcedChunkManager.Watchers)(Object)to.getPlayerManager()).fish$watching(x,z))
                        to.theChunkProviderServer.unloadChunksIfNotNearSpawn(x,z);
                } catch (RuntimeException ex) { LOG.log(System.Logger.Level.WARNING,"Release "+x+","+z,ex); }
            }
            if (refs!=null && refs.isEmpty()) holds.remove(to);
            LOG.log(System.Logger.Level.DEBUG,"Travel {0}: {1} cold chunks in {2} ms",result,cold,coldNanos/1_000_000);
            task.result.complete(result);
        }
    }

    private static Result transfer(ServerPlayer player, WorldServer from, WorldServer to, Position landing) {
        var manager = from.getMinecraftServer().getConfigurationManager();
        int id = to.provider.dimensionId;
        var origin = new Position(player.posX,player.posY,player.posZ);
        double dx=player.motionX, dy=player.motionY, dz=player.motionZ;
        float fall=player.fallDistance, yaw=player.rotationYaw, pitch=player.rotationPitch;
        try {
            ScopedValue.where(MOVE,new Move(player,from,to,landing)).run(() -> manager.transferPlayerToDimension(player,id));
            if (player.dimension==id && player.worldObj==to && to.playerEntities.contains(player)) return Result.MOVED;
            if (player.worldObj==from && player.dimension==from.getDimensionId()) return Result.DENIED;
            throw new IllegalStateException("Incomplete player transfer");
        } catch (RuntimeException failure) {
            if (player.dimension!=from.getDimensionId() || player.worldObj!=from || !from.playerEntities.contains(player)) {
                try {
                    to.getPlayerManager().removePlayer(player);
                    if (to.playerEntities.contains(player)) to.removePlayerEntityDangerously(player);
                    player.dimension=from.getDimensionId();
                    player.isDead=false;
                    player.setWorld(from);
                    player.setLocationAndAngles(origin.x,origin.y,origin.z,yaw,pitch);
                    player.motionX=dx; player.motionY=dy; player.motionZ=dz; player.fallDistance=fall;
                    player.theItemInWorldManager.setWorld(from);
                    var handler=player.playerNetServerHandler;
                    handler.sendPacketToPlayer(new Packet9Respawn(player.dimension,(byte)from.difficultySetting,
                            from.getWorldInfo().getTerrainType(),from.getHeight(),player.theItemInWorldManager.getGameType(),
                            from.getWorldCreationTime(),from.getTotalWorldTime()));
                    if (!from.playerEntities.contains(player)) JoinAdmission.restore(player,from);
                    from.getPlayerManager().removePlayer(player);
                    player.loadedChunks.clear();
                    from.getPlayerManager().addPlayer(player);
                    handler.setPlayerLocation(origin.x,origin.y,origin.z,yaw,pitch);
                    manager.updateTimeAndWeatherForPlayer(player,from);
                    manager.syncPlayerInventory(player);
                    PayloadSession.of(handler.netManager).switchDimension(player.dimension);
                } catch (RuntimeException recovery) {
                    failure.addSuppressed(recovery);
                    player.playerNetServerHandler.kickPlayerFromServer("Dimension recovery failed");
                }
            }
            throw failure;
        }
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

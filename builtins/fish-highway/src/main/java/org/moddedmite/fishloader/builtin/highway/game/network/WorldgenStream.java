package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.minecraft.network.codec.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.*;
import org.moddedmite.fishloader.builtin.highway.game.network.ChunkSubscriptions.*;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenSync.*;

/** One game-thread stream per connection. Only the server owns watches and the dirty queue. */
final class WorldgenStream {
    record Column(Header header,byte[] body) implements Clientbound {}
    record Request(boolean applied,long session,long epoch,int dimension,int x,int z,long watch,long seq) implements Serverbound {}

    static final StreamCodec<StreamCodec.IO,Clientbound> CHUNK = StreamCodec.ofIO((out,msg) -> {
        if (msg instanceof Switch p) {
            out.writeByte(0);
            out.writeLong(p.session());
            out.writeLong(p.epoch());
            out.writeInt(p.dimension());
            return;
        }
        var column = (Column)msg;
        var h = column.header;
        out.writeByte(switch (h.kind()) {
            case FULL -> 1;
            case DELTA -> 2;
            case LIGHT -> 3;
            case BIOMES -> 4;
            case DROP -> 5;
        });
        out.writeLong(h.session());
        out.writeLong(h.epoch());
        out.writeInt(h.dimension());
        out.writeInt(h.x());
        out.writeInt(h.z());
        out.writeLong(h.watch());
        out.writeLong(h.seq());
        out.writeLong(h.base());
        ByteBufCodecs.IO_VAR_INT.encode(StreamCodec.IO.writing(out),column.body.length);
        out.write(column.body);
    },in -> {
        int kind = in.readUnsignedByte();
        long session = in.readLong(), epoch = in.readLong();
        int dimension = in.readInt();
        if (kind==0) return new Switch(session,epoch,dimension);
        var type = switch (kind) {
            case 1 -> Kind.FULL;
            case 2 -> Kind.DELTA;
            case 3 -> Kind.LIGHT;
            case 4 -> Kind.BIOMES;
            case 5 -> Kind.DROP;
            default -> throw new IOException("Invalid column kind");
        };
        Header header;
        try {
            header = new Header(type,session,epoch,dimension,in.readInt(),in.readInt(),
                    in.readLong(),in.readLong(),in.readLong());
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid column header",invalid);
        }
        int length = ByteBufCodecs.IO_VAR_INT.decode(StreamCodec.IO.reading(in));
        if (length<0 || length>PayloadParts.LIMIT-128 || (kind==5)!=(length==0))
            throw new IOException("Invalid column length");
        byte[] body = new byte[length];
        in.readFully(body);
        return new Column(header,body);
    });

    static final StreamCodec<StreamCodec.IO,Serverbound> REQUEST = StreamCodec.ofIO((out,msg) -> {
        if (msg instanceof Ready p) {
            out.writeByte(0);
            out.writeLong(p.session());
            out.writeLong(p.epoch());
            out.writeInt(p.dimension());
        } else if (msg instanceof WorldgenActions.Action action) {
            out.writeByte(2);
            WorldgenActions.write(out,action);
        } else {
            var p = (Request)msg;
            out.writeByte(p.applied ? 3 : 1);
            out.writeLong(p.session);
            out.writeLong(p.epoch);
            out.writeInt(p.dimension);
            out.writeInt(p.x);
            out.writeInt(p.z);
            out.writeLong(p.watch);
            out.writeLong(p.seq);
        }
    },in -> {
        int kind = in.readUnsignedByte();
        if (kind==2) return WorldgenActions.read(in);
        long session = in.readLong(), epoch = in.readLong();
        int dimension = in.readInt();
        if (kind==0) return new Ready(session,epoch,dimension);
        if (kind!=1 && kind!=3) throw new IOException("Invalid column request");
        return new Request(kind==3,session,epoch,dimension,in.readInt(),in.readInt(),in.readLong(),in.readLong());
    });

    private record Pos(int x,int z) {}
    private record Watch(long id,long seq) {}
    private static final int MAX_IN_FLIGHT = 8;
    private final LinkedHashMap<Pos,Long> awaiting = new LinkedHashMap<>();
    private final Map<Pos,Watch> watches = new HashMap<>();
    private final LinkedHashMap<Pos,WorldgenUpdates> dirty = new LinkedHashMap<>();
    private final ChunkSubscriptions subscriptions = new ChunkSubscriptions();
    final WorldgenActions actions = new WorldgenActions();
    private Ready scope;
    private WorldgenLayout.Entry entry;
    private long nextWatch;
    private boolean preferRefresh;

    void reset(Ready next,WorldgenLayout layout) {
        deferred.clear();
        actions.reset();
        scope = next;
        entry = next==null ? null : layout.dimensions().get(next.dimension());
        subscriptions.reset(next);
        watches.clear();
        awaiting.clear();
        dirty.clear();
        nextWatch = 0;
        preferRefresh = false;
    }

    // Publishing a chunk can pump more packets. Keep column publication and ACKs in wire order.
    private final java.util.ArrayDeque<Runnable> deferred = new java.util.ArrayDeque<>();
    private boolean receiving;

    void receive(Column column,World world,WorldgenChunkData.Listener listener,Consumer<Serverbound> reply) {
        if (receiving) {
            if (deferred.size()>=64) throw new IllegalStateException("Too many nested column updates");
            deferred.add(() -> applyColumn(column,world,listener,reply));
            return;
        }
        receiving = true;
        try {
            applyColumn(column,world,listener,reply);
            while (!deferred.isEmpty()) deferred.remove().run();
        } finally {
            deferred.clear();
            receiving = false;
        }
    }

    private void applyColumn(Column column,World world,WorldgenChunkData.Listener listener,Consumer<Serverbound> reply) {
        var h = column.header;
        var result = subscriptions.apply(h,() -> {
            if (entry==null || world.getDimensionId()!=h.dimension() || !world.isChunkWithinBlockDomain(h.x(),h.z()))
                throw new IllegalStateException("No active extended client world");
            try {
                if (h.kind()==Kind.FULL || h.kind()==Kind.DROP) {
                    var chunk = h.kind()==Kind.DROP ? null : WorldgenChunkData.decode(world,h.x(),h.z(),entry,column.body);
                    return () -> listener.highway$cache(world).highway$publish(h.x(),h.z(),chunk);
                }
                var current = listener.highway$cache(world).highway$current(h.x(),h.z());
                if (current==null) return null;
                var update = WorldgenUpdates.prepare(current,entry,h.kind(),column.body);
                return () -> {
                    var cache = listener.highway$cache(world);
                    if (current!=cache.highway$current(h.x(),h.z())) throw new IllegalStateException("Stale column");
                    update.run();
                    ExtendedChunk.of(current).revision++;
                    cache.highway$publish(h.x(),h.z(),current);
                };
            } catch (IOException ex) { throw new UncheckedIOException(ex); }
        });
        if (result==Result.RESYNC || result==Result.APPLIED && h.kind()==Kind.FULL)
            reply.accept(new Request(result==Result.APPLIED,h.session(),h.epoch(),h.dimension(),h.x(),h.z(),h.watch(),subscriptions.sequence(h)));
    }

    boolean ready(int dimension) { return scope!=null && scope.dimension()==dimension; }

    boolean timedOut(long now) {
        return !awaiting.isEmpty() && now-awaiting.firstEntry().getValue()>=PayloadParts.TIMEOUT;
    }

    boolean watched(int x,int z) {
        var pos = new Pos(x,z);
        return watches.containsKey(pos) && !awaiting.containsKey(pos);
    }

    boolean watching(int x,int z,long id) {
        var pos = new Pos(x,z);
        var watch = watches.get(pos);
        return watch!=null && watch.id==id && !awaiting.containsKey(pos);
    }

    void action(EntityPlayer player,WorldgenActions.Intent intent,BlockPos pos,EnumFace face,boolean ctrl,Consumer<Serverbound> send) {
        if (entry==null || !entry.layout().physical().contains(pos.getY())) return;
        long watch = subscriptions.activeWatch(pos.getX()>>4,pos.getZ()>>4);
        actions.send(scope,watch,player,intent,pos,face,ctrl,send);
    }

    void handle(WorldgenActions.Action action,ServerPlayer player) {
        if (entry!=null && action.session()==scope.session() && action.epoch()==scope.epoch()
                && action.dimension()==scope.dimension()) actions.handle(action,player,this);
    }

    void request(Request request,ServerPlayer player) {
        if (scope==null || scope.session()!=request.session || scope.epoch()!=request.epoch
                || scope.dimension()!=request.dimension) return;
        var pos = new Pos(request.x,request.z);
        var watch = watches.get(pos);
        if (watch==null || watch.id!=request.watch || player.dimension!=scope.dimension()
                || !(player.worldObj instanceof WorldServer level) || level.getDimensionId()!=scope.dimension()) return;
        if (request.applied) {
            if (request.seq!=watch.seq || !awaiting.containsKey(pos)
                    || !level.getPlayerManager().isPlayerWatchingChunk(player,pos.x,pos.z)) return;
            var chunk = Dimensions.getChunkNow(level,pos.x,pos.z);
            if (chunk==null) return;
            awaiting.remove(pos);
            level.getEntityTracker().func_85172_a(player,chunk);
        } else if (!awaiting.containsKey(pos) && request.seq>=0 && request.seq<watch.seq) {
            pending(pos).resync();
            preferRefresh = true;
        }
    }

    private WorldgenUpdates pending(Pos pos) {
        return dirty.computeIfAbsent(pos,ignored -> new WorldgenUpdates());
    }

    void biomes(int dimension,int cx,int cz) {
        var pos = new Pos(cx,cz);
        if (entry!=null && scope.dimension()==dimension && watches.containsKey(pos)) pending(pos).biomes();
    }

    void changed(int dimension,int x,int y,int z) {
        if (entry==null || scope.dimension()!=dimension || !entry.layout().physical().contains(y)) return;
        var center = new Pos(x>>4,z>>4);
        if (watches.containsKey(center)) pending(center).block(new BlockPos(x,y,z),entry);
        // A light source can affect the eight adjoining columns.
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            if (dx==0 && dz==0) continue;
            var pos = new Pos(center.x+dx,center.z+dz);
            if (watches.containsKey(pos)) pending(pos).light();
        }
    }

    private Header header(Kind kind,Pos pos,Watch watch) {
        return new Header(kind,scope.session(),scope.epoch(),scope.dimension(),pos.x,pos.z,watch.id,watch.seq,
                kind==Kind.DROP || kind==Kind.FULL ? 0 : watch.seq-1);
    }

    void drop(int dimension,int x,int z,Consumer<Clientbound> send) {
        if (entry==null || scope.dimension()!=dimension) return;
        var pos = new Pos(x,z);
        var old = watches.remove(pos);
        awaiting.remove(pos);
        dirty.remove(pos);
        if (old!=null) send.accept(new Column(header(Kind.DROP,pos,new Watch(old.id,old.seq+1)),new byte[0]));
    }

    void tick(ServerPlayer player,Consumer<Clientbound> send) {
        if (entry==null || player.dimension!=scope.dimension() || !(player.worldObj instanceof WorldServer level)
                || level.getDimensionId()!=scope.dimension()) return;
        if (!dirty.isEmpty() && (preferRefresh || player.loadedChunks.isEmpty())) {
            preferRefresh = false;
            var pos = dirty.firstEntry().getKey();
            if (awaiting.containsKey(pos) || (awaiting.size()>=MAX_IN_FLIGHT && dirty.get(pos).kind()==Kind.FULL)) {
                dirty.putLast(pos,dirty.remove(pos));
                return;
            }
            if (!level.getPlayerManager().isPlayerWatchingChunk(player,pos.x,pos.z)) {
                drop(player.dimension,pos.x,pos.z,send);
                return;
            }
            var chunk = Dimensions.getChunkNow(level,pos.x,pos.z);
            if (chunk!=null) transmit(chunk,dirty.get(pos),send);
            else dirty.putLast(pos,dirty.remove(pos));
            return;
        }
        if (awaiting.size()>=MAX_IN_FLIGHT) {
            preferRefresh = true;
            return;
        }
        var iterator = player.loadedChunks.iterator();
        while (iterator.hasNext()) {
            var location = (ChunkCoordIntPair)iterator.next();
            int x = location.chunkXPos, z = location.chunkZPos;
            var chunk = Dimensions.getChunkNow(level,x,z);
            if (chunk==null) continue;
            iterator.remove();
            if (!level.getPlayerManager().isPlayerWatchingChunk(player,x,z)) continue;
            if (awaiting.containsKey(new Pos(x,z))) continue;
            transmit(chunk,null,send);
            preferRefresh = true;
            return;
        }
    }

    private void transmit(Chunk chunk,WorldgenUpdates update,Consumer<Clientbound> send) {
        if (entry==null || chunk.worldObj.getDimensionId()!=scope.dimension())
            throw new IllegalStateException("Wrong subscription dimension");
        var pos = new Pos(chunk.xPosition,chunk.zPosition);
        var old = watches.get(pos);
        var next = old==null ? new Watch(++nextWatch,1) : new Watch(old.id,old.seq+1);
        try {
            var kind = old==null || update==null ? Kind.FULL : update.kind();
            var body = kind==Kind.FULL ? WorldgenChunkData.encode(chunk,entry) : update.encode(chunk,entry);
            send.accept(new Column(header(kind,pos,next),body));
            watches.put(pos,next);
            if (kind==Kind.FULL) awaiting.put(pos,System.nanoTime());
            dirty.remove(pos);
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
}

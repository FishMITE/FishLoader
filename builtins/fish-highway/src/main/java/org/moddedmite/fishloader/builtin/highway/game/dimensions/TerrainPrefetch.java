package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.util.*;
import net.minecraft.ServerPlayer;
import net.minecraft.World;
import net.minecraft.WorldServer;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.Chunk;

/** One pool per open save. Player demand is speculative and never acquires a chunk ticket. */
public final class TerrainPrefetch implements AutoCloseable {
    private static final int SCANS = 8;
    private final Dimensions.Layout layout;
    private final TerrainScheduler scheduler = new TerrainScheduler(
            new TerrainScheduler.Limits(2,6,8,32,96L<<20,60));
    private final Map<Integer,TerrainScheduler.Binding> bindings = new HashMap<>();
    private final Map<ServerPlayer,Watch> watches = new IdentityHashMap<>();
    private int cursor;

    TerrainPrefetch(Dimensions.Layout layout) {
        this.layout = layout;
        layout.keys().forEach((id,key) -> layout.factories().get(key).prefetchWork(key).ifPresent(work ->
                bindings.put(id,new TerrainScheduler.Binding(work,16L<<20,1L<<20))));
    }

    private TerrainScheduler.Binding binding(World world) {
        if (Thread.currentThread()!=layout.owner() || Dimensions.layout()!=layout ||
                !(world.provider instanceof Dimensions.Provider) || world.isRemote ||
                layout.server().worldServerForDimension(world.getDimensionId())!=world) return null;
        return bindings.get(world.getDimensionId());
    }

    public Optional<TerrainScheduler.Subscription> request(WorldServer world,int x,int z) {
        var input = binding(world);
        if (input==null || !world.isChunkWithinBlockDomain(x,z) || Dimensions.getChunkNow(world,x,z)!=null)
            return Optional.empty();
        return scheduler.request(input,new Chunk(x,z));
    }

    Optional<PreparedTerrain> claim(World world,int x,int z) {
        var input = binding(world);
        return input==null ? Optional.empty() : scheduler.claim(input,new Chunk(x,z));
    }

    void discard(World world,int x,int z) {
        var input = binding(world);
        if (input!=null) scheduler.invalidate(input,new Chunk(x,z));
    }

    public TerrainScheduler.Stats stats() { return scheduler.stats(); }

    private static final class Watch {
        final WorldServer world;
        double x,z;
        Chunk target;
        TerrainScheduler.Subscription subscription;

        Watch(WorldServer world, ServerPlayer player) {
            this.world = world;
            x = player.posX;
            z = player.posZ;
        }

        void clear() {
            if (subscription!=null) subscription.close();
            subscription = null;
            target = null;
        }
    }

    static Chunk ahead(double x,double z,double dx,double dz,int radius) {
        int cx = (int)Math.floor(x)>>4, cz = (int)Math.floor(z)>>4;
        if (Math.abs(dx)>=Math.abs(dz)) cx += dx>0 ? radius+1 : -radius-1;
        else cz += dz>0 ? radius+1 : -radius-1;
        return new Chunk(cx,cz);
    }

    void tick() {
        scheduler.tick();
        var manager = layout.server().getConfigurationManager();
        var players = manager.playerEntityList;
        if (bindings.isEmpty()) return;
        var connected = Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
        connected.addAll(players);
        watches.entrySet().removeIf(entry -> {
            var p = entry.getKey();
            if (p.worldObj==entry.getValue().world && p.isEntityAlive() && connected.contains(p)) return false;
            entry.getValue().clear();
            return true;
        });
        for (int i=0;i<Math.min(SCANS,players.size());i++) {
            if (cursor>=players.size()) cursor = 0;
            var player = (ServerPlayer)players.get(cursor++);
            if (!(player.worldObj instanceof WorldServer world) || binding(world)==null || !player.isEntityAlive()) continue;
            var watch = watches.computeIfAbsent(player,p -> new Watch(world,p));
            double dx = player.posX-watch.x, dz = player.posZ-watch.z;
            watch.x = player.posX;
            watch.z = player.posZ;
            if (dx==0 && dz==0) continue;
            var next = ahead(player.posX,player.posZ,dx,dz,manager.getViewDistance());
            if (next.equals(watch.target) && watch.subscription.active()) continue;
            watch.clear();
            request(world,next.x(),next.z()).ifPresent(subscription -> {
                watch.target = next;
                watch.subscription = subscription;
            });
        }
    }

    public void close() {
        scheduler.close();
        watches.clear();
        bindings.clear();
    }
}

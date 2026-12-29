package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import net.minecraft.World;
import net.minecraft.core.BlockPos;

/** No tile or world references retained in pending values. */
public final class ModelRefresh {
    private static final Map<World,Set<BlockPos>> pending=new WeakHashMap<>();
    public static synchronized void request(World world,int x,int y,int z) {
        pending.computeIfAbsent(world,k->new HashSet<>()).add(new BlockPos(x,y,z));
    }

    public static synchronized void discard(World world) { pending.remove(world); }

    public static void flush(World world) {
        Set<BlockPos> updates;
        synchronized (ModelRefresh.class) {
            updates=pending.remove(world);

        }
        if (updates==null) return;
        for (var pos:updates) {
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            if (world.blockExists(x,y,z)) world.markBlockRangeForRenderUpdate(x-1,y-1,z-1,x+1,y+1,z+1);
        }
    }
}

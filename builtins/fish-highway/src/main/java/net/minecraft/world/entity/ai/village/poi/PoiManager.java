package net.minecraft.world.entity.ai.village.poi;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.EntityVillager;
import net.minecraft.World;
import net.minecraft.core.BlockPos;

/** Server-thread reservations. Saved site memories are reclaimed when their occupants load. */
public final class PoiManager {
    private static final Map<World, PoiManager> LEVELS = new WeakHashMap<>();
    private final Map<BlockPos, WeakReference<EntityVillager>> claims = new HashMap<>();

    private PoiManager() {}

    public static PoiManager of(World world) {
        return LEVELS.computeIfAbsent(world, ignored -> new PoiManager());
    }

    public boolean available(BlockPos pos, EntityVillager mob) {
        var ref = claims.get(pos);
        var current = ref == null ? null : ref.get();
        return current == null || current == mob || !current.isEntityAlive() || current.worldObj != mob.worldObj;
    }

    public boolean take(BlockPos pos, EntityVillager mob) {
        if (!available(pos, mob)) return false;
        claims.put(pos, new WeakReference<>(mob));
        return true;
    }

    public void release(BlockPos pos, EntityVillager mob) {
        var ref = claims.get(pos);
        if (ref != null && ref.get() == mob) claims.remove(pos);
    }

    public static void leave(World world, EntityVillager mob) {
        var manager = LEVELS.get(world);
        if (manager != null) manager.claims.values().removeIf(ref -> ref.get() == null || ref.get() == mob);
    }
}

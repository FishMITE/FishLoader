package org.moddedmite.fishloader.builtin.highway.game.entity.ai;

import java.util.*;
import java.lang.ref.WeakReference;
import net.minecraft.EntityLiving;
import net.minecraft.core.BlockPos;

/** Compatibility only. These temporary claims never affect persistent POI tickets. */
public final class LegacyPoiClaims {
    private final Map<BlockPos, WeakReference<EntityLiving>> sites = new HashMap<>();
    private final Map<EntityLiving, Set<BlockPos>> owners = new WeakHashMap<>();

    public boolean available(BlockPos pos, EntityLiving mob) {
        var ref = sites.get(pos);
        var current = ref == null ? null : ref.get();
        return current == null || current == mob || !current.isEntityAlive() || current.worldObj != mob.worldObj;
    }

    public boolean take(BlockPos pos, EntityLiving mob) {
        if (!available(pos, mob)) return false;
        sites.put(pos, new WeakReference<>(mob));
        owners.computeIfAbsent(mob, ignored -> new HashSet<>()).add(pos);
        return true;
    }

    public void release(BlockPos pos, EntityLiving mob) {
        var ref = sites.get(pos);
        if (ref != null && ref.get() == mob) sites.remove(pos);
        var held = owners.get(mob);
        if (held != null) held.remove(pos);
    }

    public void leave(EntityLiving mob) {
        var held = owners.remove(mob);
        if (held != null) held.forEach(pos -> release(pos, mob));
    }
}

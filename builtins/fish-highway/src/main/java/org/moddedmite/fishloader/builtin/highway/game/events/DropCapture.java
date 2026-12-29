package org.moddedmite.fishloader.builtin.highway.game.events;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Nested deaths own separate buffers. Flush outside the capture scope. */
public final class DropCapture {
    private static final ScopedValue<DropCapture> ACTIVE = ScopedValue.newInstance();
    private final List<EntityItem> items = new ArrayList<>();
    private final World world;

    private DropCapture(World world) { this.world = world; }

    public static boolean capture(World world, Entity entity) {
        if (!(entity instanceof EntityItem item) || !ACTIVE.isBound()) return false;
        var capture = ACTIVE.get();
        return capture.world == world && capture.items.add(item);
    }

    public static void death(EntityLivingBase victim, DamageSource source, Runnable action) {
        var capture = new DropCapture(victim.worldObj);
        var extension = (net.neoforged.neoforge.common.extensions.IEntityExtension)victim;
        var previous = extension.captureDrops(capture.items);
        try {
            ScopedValue.where(ACTIVE, capture).run(action);
        } finally {
            extension.captureDrops(previous);
        }
        // Do not let an outer death capture a nested victim's drops.
        ScopedValue.where(ACTIVE, new DropCapture(null)).run(() -> capture.flush(victim, source));
    }

    private void flush(EntityLivingBase victim, DamageSource source) {
        if (!EVENT_BUS.post(new LivingDropsEvent(victim, source, items)).isCanceled()) {
            var outer = ((net.neoforged.neoforge.common.extensions.IEntityExtension)victim).captureDrops();
            if (outer != null) outer.addAll(items);
            else for (var item : items) world.spawnEntityInWorld(item);
        }
    }
}

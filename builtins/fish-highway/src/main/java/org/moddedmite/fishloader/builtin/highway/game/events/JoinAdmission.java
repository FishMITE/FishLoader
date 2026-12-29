package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.PlayerTravel;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Carry one decision through nested native calls, only for the exact entity and destination. */
public final class JoinAdmission {
    public static final ScopedValue<JoinAdmission> CURRENT = ScopedValue.newInstance();
    private Entity entity;
    private World level;

    public static boolean approved(Entity entity, World level) {
        return CURRENT.isBound() && CURRENT.get().entity == entity && CURRENT.get().level == level;
    }

    public boolean admit(Entity entity, World level) {
        if (EVENT_BUS.post(new EntityJoinLevelEvent(entity, level)).isCanceled()) return false;
        this.entity = entity;
        this.level = level;
        return true;
    }

    public ServerPlayer replacement() { return (ServerPlayer)entity; }

    /** Reattach the original member after an interrupted native switch. */
    public static void restore(ServerPlayer player, WorldServer source) {
        var admission = new JoinAdmission();
        admission.entity = player;
        admission.level = source;
        if (!ScopedValue.where(CURRENT,admission).call(() -> source.spawnEntityInWorld(player)))
            throw new IllegalStateException("Cannot restore player to source world");
    }

    public static void travel(ServerPlayer player, int id, Runnable move) {
        var layout = Dimensions.layout();
        if (layout != null && (layout.offline(id).isPresent()
                || layout.keys().containsKey(id) && !PlayerTravel.transferring(player,id))) return;
        WorldServer target = player.mcServer.worldServerForDimension(id);
        if (approved(player, target)) {
            move.run();
            return;
        }
        if (target == null || EVENT_BUS.post(new EntityTravelToDimensionEvent(player, id)).isCanceled()) return;
        var admission = new JoinAdmission();
        if (admission.admit(player, target)) ScopedValue.where(CURRENT, admission).run(move);
    }
}

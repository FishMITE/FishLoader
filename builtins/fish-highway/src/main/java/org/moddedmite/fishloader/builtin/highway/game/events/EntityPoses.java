package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.Entity;
import net.minecraft.EntityPlayer;
import net.minecraft.world.entity.Pose;

public final class EntityPoses {
    private EntityPoses() {}

    // The sleep and death paths both call setSizeProne, sometimes before setting their flags.
    public static final ScopedValue<EntityPlayer> PRONE = ScopedValue.newInstance();

    public static Pose requested(Entity entity) {
        if (PRONE.isBound() && PRONE.get() == entity)
            return PRONE.get().getHealth() <= 0 ? Pose.DYING : Pose.SLEEPING;
        return Pose.STANDING;
    }
}

package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.EntityEvent;

public abstract class LivingEvent extends EntityEvent {

    protected LivingEvent(EntityLivingBase entity) {
        super(entity);
    }

    @Override public EntityLivingBase getEntity() { return (EntityLivingBase) super.getEntity(); }
}

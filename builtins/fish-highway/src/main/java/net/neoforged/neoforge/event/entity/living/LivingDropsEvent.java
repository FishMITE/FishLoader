package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public class LivingDropsEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private final java.util.Collection<EntityItem> drops;

    public LivingDropsEvent(EntityLivingBase entity, DamageSource source, java.util.Collection<EntityItem> drops) {
        super(entity);
        this.source = source;
        this.drops = drops;
    }

    public DamageSource getSource() { return source; }

    public java.util.Collection<EntityItem> getDrops() { return drops; }
}

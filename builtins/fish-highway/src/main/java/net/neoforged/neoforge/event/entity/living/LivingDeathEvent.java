package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public class LivingDeathEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;

    public LivingDeathEvent(EntityLivingBase entity, DamageSource source) {
        super(entity);
        this.source = source;
    }

    public DamageSource getSource() { return source; }
}

package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public class LivingIncomingDamageEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private final float originalAmount;

    public LivingIncomingDamageEvent(EntityLivingBase entity, DamageSource source, float originalAmount) {
        super(entity);
        this.source = source;
        this.originalAmount = originalAmount;
    }

    public DamageSource getSource() { return source; }

    public float getOriginalAmount() { return originalAmount; }

    private float modified = Float.NaN;
    public float getAmount() { return Float.isNaN(modified) ? getOriginalAmount() : modified; }
    public void setAmount(float value) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid Amount " + value);
        modified = value;
    }
}

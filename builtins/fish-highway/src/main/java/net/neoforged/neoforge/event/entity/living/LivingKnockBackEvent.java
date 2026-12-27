package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public class LivingKnockBackEvent extends LivingEvent implements ICancellableEvent {
    private final float originalStrength;

    public LivingKnockBackEvent(EntityLivingBase entity, float originalStrength) {
        super(entity);
        this.originalStrength = originalStrength;
    }

    public float getOriginalStrength() { return originalStrength; }

    private float modified = Float.NaN;
    public float getStrength() { return Float.isNaN(modified) ? getOriginalStrength() : modified; }
    public void setStrength(float value) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid Strength " + value);
        modified = value;
    }
}

package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public class LivingHealEvent extends LivingEvent implements ICancellableEvent {
    private final float originalAmount;

    public LivingHealEvent(EntityLivingBase entity, float originalAmount) {
        super(entity);
        this.originalAmount = originalAmount;
    }

    public float getOriginalAmount() { return originalAmount; }

    private float modified = Float.NaN;
    public float getAmount() { return Float.isNaN(modified) ? getOriginalAmount() : modified; }
    public void setAmount(float value) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid Amount " + value);
        modified = value;
    }
}

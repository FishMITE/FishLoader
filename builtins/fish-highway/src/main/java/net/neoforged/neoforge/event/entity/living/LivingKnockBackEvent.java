package net.neoforged.neoforge.event.entity.living;

import net.minecraft.EntityLivingBase;
import net.neoforged.bus.api.ICancellableEvent;

public final class LivingKnockBackEvent extends LivingEvent implements ICancellableEvent {
    private final float originalStrength;
    private final double originalRatioX, originalRatioZ;
    private float strength;
    private double ratioX, ratioZ;

    public LivingKnockBackEvent(EntityLivingBase target, float strength, double ratioX, double ratioZ) {
        super(target);
        this.originalStrength = this.strength = strength;
        this.originalRatioX = this.ratioX = ratioX;
        this.originalRatioZ = this.ratioZ = ratioZ;
    }

    public float getOriginalStrength() { return originalStrength; }
    public double getOriginalRatioX() { return originalRatioX; }
    public double getOriginalRatioZ() { return originalRatioZ; }
    public float getStrength() { return strength; }
    public double getRatioX() { return ratioX; }
    public double getRatioZ() { return ratioZ; }

    public void setStrength(float strength) {
        if (!Float.isFinite(strength) || strength < 0) throw new IllegalArgumentException("Invalid strength");
        this.strength = strength;
    }
    public void setRatioX(double x) {
        if (!Double.isFinite(x)) throw new IllegalArgumentException("Invalid X ratio");
        ratioX = x;
    }
    public void setRatioZ(double z) {
        if (!Double.isFinite(z)) throw new IllegalArgumentException("Invalid Z ratio");
        ratioZ = z;
    }
}

package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;

public final class CriticalHitEvent extends PlayerEvent {
    private final Entity target;
    private final boolean vanilla;
    private boolean critical;
    private float multiplier;
    public CriticalHitEvent(EntityPlayer player, Entity target, boolean vanilla) {
        super(player);
        this.target = target;
        this.vanilla = critical = vanilla;
        multiplier = getVanillaMultiplier();
    }
    public Entity getTarget() { return target; }
    public boolean isVanillaCritical() { return vanilla; }
    public float getVanillaMultiplier() { return vanilla ? 1.5F : 1; }
    public boolean isCriticalHit() { return critical; }
    public void setCriticalHit(boolean value) { critical = value; }
    public float getDamageMultiplier() { return multiplier; }
    public void setDamageMultiplier(float value) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid multiplier");
        multiplier = value;
    }
}

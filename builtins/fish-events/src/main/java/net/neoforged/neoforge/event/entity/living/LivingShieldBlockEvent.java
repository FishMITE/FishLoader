package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;

public final class LivingShieldBlockEvent extends LivingEvent {
    private final DamageSource source;
    private final float incoming, original;
    private float blocked;
    private boolean enabled = true;
    private int wear = -1;

    public LivingShieldBlockEvent(EntityPlayer player, DamageSource source, float amount) {
        super(player);
        this.source = source;
        incoming = amount;
        original = blocked = amount - Math.max(1, amount / 2);
    }
    public DamageSource getDamageSource() { return source; }
    public boolean getBlocked() { return enabled; }
    public void setBlocked(boolean value) { enabled = value; }
    public float getOriginalBlockedDamage() { return original; }
    public float getBlockedDamage() { return enabled ? blocked : 0; }
    public void setBlockedDamage(float value) {
        if (!Float.isFinite(value) || value < 0 || value > incoming) throw new IllegalArgumentException("Invalid block");
        blocked = value;
    }
    public float remaining() { return incoming - getBlockedDamage(); }
    public void setShieldDamage(int value) {
        if (value < 0) throw new IllegalArgumentException("Negative wear");
        wear = value;
    }
    public int shieldDamage(int vanilla) { return wear < 0 ? vanilla : wear; }
}

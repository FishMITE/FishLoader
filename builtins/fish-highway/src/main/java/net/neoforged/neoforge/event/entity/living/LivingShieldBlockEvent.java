package net.neoforged.neoforge.event.entity.living;

import java.util.Optional;
import net.minecraft.DamageSource;
import net.minecraft.EntityLivingBase;
import net.neoforged.neoforge.common.damagesource.DamageContainer;

public final class LivingShieldBlockEvent extends LivingEvent {
    private final DamageContainer container;
    private final float original;
    private final boolean originalBlock;
    private float blocked;
    private boolean enabled;
    private int wear = -1;

    public LivingShieldBlockEvent(EntityLivingBase blocker, DamageContainer container,
                                  Optional<Float> blockedDamage, boolean originalBlockedState) {
        super(blocker);
        this.container = container;
        original = blocked = blockedDamage.orElse(0F);
        originalBlock = enabled = originalBlockedState;
    }
    public DamageContainer getDamageContainer() { return container; }
    public DamageSource getDamageSource() { return container.getSource(); }
    public boolean getOriginalBlock() { return originalBlock; }
    public boolean getBlocked() { return enabled; }
    public void setBlocked(boolean value) { enabled = value; }
    public float getOriginalBlockedDamage() { return original; }
    public float getBlockedDamage() { return Math.min(container.getNewDamage(), blocked); }
    public Optional<Float> getOptionalBlockedDamage() {
        float value = getBlockedDamage();
        return value > 0 ? Optional.of(value) : Optional.empty();
    }
    public void setBlockedDamage(float value) {
        if (!Float.isFinite(value)) throw new IllegalArgumentException("Invalid blocked amount");
        blocked = Math.clamp(value, 0F, container.getNewDamage());
    }
    public void setShieldDamage(int value) { wear = value; }
    public int shieldDamage() { return enabled ? wear : 0; }
}

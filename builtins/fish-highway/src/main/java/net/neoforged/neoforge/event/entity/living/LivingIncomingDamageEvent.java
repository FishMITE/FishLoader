package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.common.damagesource.IReductionFunction;

public class LivingIncomingDamageEvent extends LivingEvent implements ICancellableEvent {
    private final DamageContainer container;
    public LivingIncomingDamageEvent(EntityLivingBase entity, DamageContainer container) {
        super(entity);
        this.container = container;
    }
    public DamageContainer getContainer() { return container; }
    public DamageSource getSource() { return container.getSource(); }
    public float getOriginalAmount() { return container.getOriginalDamage(); }
    public float getAmount() { return container.getNewDamage(); }
    public void setAmount(float value) { container.setNewDamage(value); }
    public void addReductionModifier(DamageContainer.Reduction type, IReductionFunction modifier) {
        container.addModifier(type, modifier);
    }
    public void setInvulnerabilityTicks(int ticks) { container.setPostAttackInvulnerabilityTicks(ticks); }
}

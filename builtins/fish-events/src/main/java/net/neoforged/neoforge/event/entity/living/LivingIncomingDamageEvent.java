package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public class LivingIncomingDamageEvent extends LivingEvent implements ICancellableEvent {
    private final DamageContainer container;
    public LivingIncomingDamageEvent(EntityLivingBase entity, DamageSource source, float originalAmount) {
        this(entity, new DamageContainer(source, originalAmount));
    }
    public LivingIncomingDamageEvent(EntityLivingBase entity, DamageContainer container) {
        super(entity);
        this.container = container;
    }
    public DamageContainer getContainer() { return container; }
    public DamageSource getSource() { return container.getSource(); }
    public float getOriginalAmount() { return container.getOriginalDamage(); }
    public float getAmount() { return container.getNewDamage(); }
    public void setAmount(float value) { container.setNewDamage(value); }
}

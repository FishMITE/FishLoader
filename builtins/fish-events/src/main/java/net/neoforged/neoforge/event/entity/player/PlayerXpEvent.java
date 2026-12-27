package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class PlayerXpEvent extends Event {
    private final EntityPlayer entity;
    private final EntityXPOrb orb;
    private int amount;
    public PlayerXpEvent(EntityPlayer entity, EntityXPOrb orb, int amount) {
        this.entity = entity;
        this.orb = orb;
        this.amount = amount;
    }
    public EntityPlayer getEntity() { return entity; }
    public EntityXPOrb getOrb() { return orb; }
    public int getAmount() { return amount; }
    public void setAmount(int value) { amount = value; }
    public static final class PickupXp extends PlayerXpEvent implements ICancellableEvent {
        public PickupXp(EntityPlayer entity, EntityXPOrb orb, int amount) {
            super(entity, orb, amount);
        }
    }
    public static final class XpChange extends PlayerXpEvent implements ICancellableEvent {
        public XpChange(EntityPlayer entity, EntityXPOrb orb, int amount) {
            super(entity, orb, amount);
        }
    }
}

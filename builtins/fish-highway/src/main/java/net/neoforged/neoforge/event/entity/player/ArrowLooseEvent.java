package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class ArrowLooseEvent extends Event implements ICancellableEvent {
    private final EntityPlayer entity;
    private final ItemStack bow;
    private int charge;

    public ArrowLooseEvent(EntityPlayer entity, ItemStack bow, int charge) {
        this.entity = entity;
        this.bow = bow;
        this.charge = charge;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getBow() { return bow; }
    public int getCharge() { return charge; }
    public void setCharge(int value) { charge = value; }

}

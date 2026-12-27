package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class ArrowNockEvent extends Event implements ICancellableEvent {
    private final EntityPlayer entity;
    private final ItemStack bow;
    private final boolean hasAmmo;

    public ArrowNockEvent(EntityPlayer entity, ItemStack bow, boolean hasAmmo) {
        this.entity = entity;
        this.bow = bow;
        this.hasAmmo = hasAmmo;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getBow() { return bow; }
    public boolean getHasAmmo() { return hasAmmo; }
    public boolean hasAmmo() { return hasAmmo; }
}

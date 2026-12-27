package net.neoforged.neoforge.event.entity.item;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class ItemTossEvent extends Event implements ICancellableEvent {
    private final EntityPlayer entity;
    private final ItemStack item;
    public ItemTossEvent(EntityPlayer entity, ItemStack item) {
        this.entity = entity;
        this.item = item;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getItem() { return item; }
}

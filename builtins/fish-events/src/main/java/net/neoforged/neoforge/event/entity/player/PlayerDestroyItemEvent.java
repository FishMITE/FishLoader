package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class PlayerDestroyItemEvent extends Event {
    private final EntityPlayer entity;
    private final ItemStack original;
    public PlayerDestroyItemEvent(EntityPlayer entity, ItemStack original) {
        this.entity = entity;
        this.original = original;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getOriginal() { return original; }
}

package net.neoforged.neoforge.event.brewing;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class PlayerBrewedPotionEvent extends Event {
    private final EntityPlayer entity;
    private final ItemStack stack;
    public PlayerBrewedPotionEvent(EntityPlayer entity, ItemStack stack) {
        this.entity = entity;
        this.stack = stack;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getStack() { return stack; }
}

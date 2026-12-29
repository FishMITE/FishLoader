package net.neoforged.neoforge.event.entity.item;

import net.minecraft.*;
import net.neoforged.bus.api.*;

/** A deliberate toss. Cancellation prevents spawning after removal from the inventory. */
public final class ItemTossEvent extends ItemEvent implements ICancellableEvent {
    private final EntityPlayer player;
    public ItemTossEvent(EntityItem entity, EntityPlayer player) {
        super(entity);
        this.player = player;
    }
    public EntityPlayer getPlayer() { return player; }
}

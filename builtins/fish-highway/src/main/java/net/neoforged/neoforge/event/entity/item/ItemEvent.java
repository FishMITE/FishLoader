package net.neoforged.neoforge.event.entity.item;

import net.minecraft.EntityItem;
import net.neoforged.neoforge.event.entity.EntityEvent;

public abstract class ItemEvent extends EntityEvent {
    protected ItemEvent(EntityItem item) { super(item); }
    @Override public EntityItem getEntity() { return (EntityItem)super.getEntity(); }
}

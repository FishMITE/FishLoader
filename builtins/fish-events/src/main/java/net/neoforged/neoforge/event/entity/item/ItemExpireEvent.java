package net.neoforged.neoforge.event.entity.item;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class ItemExpireEvent extends Event {
    private final EntityItem entity;
    private int extraLife;

    public ItemExpireEvent(EntityItem entity, int extraLife) {
        this.entity = entity;
        this.extraLife = extraLife;
    }
    public EntityItem getEntity() { return entity; }
    public int getExtraLife() { return extraLife; }
    public void setExtraLife(int value) { extraLife = value; }
    public void addExtraLife(int ticks) { extraLife = (int)Math.min(32766L, (long)extraLife + Math.max(0,ticks)); }
}

package net.neoforged.neoforge.event.entity.item;

import net.minecraft.*;

public final class ItemExpireEvent extends ItemEvent {
    private int extraLife;

    public ItemExpireEvent(EntityItem entity, int extraLife) {
        super(entity);
        this.extraLife = extraLife;
    }
    public int getExtraLife() { return extraLife; }
    public void setExtraLife(int value) { extraLife = value; }
    public void addExtraLife(int ticks) { extraLife = (int)Math.min(Integer.MAX_VALUE, (long)extraLife + Math.max(0,ticks)); }
}

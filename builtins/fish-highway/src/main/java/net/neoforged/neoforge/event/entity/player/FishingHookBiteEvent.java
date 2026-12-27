package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class FishingHookBiteEvent extends Event {
    private final EntityPlayer entity;
    private final EntityFishHook hookEntity;
    private final int duration;

    public FishingHookBiteEvent(EntityPlayer entity, EntityFishHook hookEntity, int duration) {
        this.entity = entity;
        this.hookEntity = hookEntity;
        this.duration = duration;
    }
    public EntityPlayer getEntity() { return entity; }
    public EntityFishHook getHookEntity() { return hookEntity; }
    public int getDuration() { return duration; }

}

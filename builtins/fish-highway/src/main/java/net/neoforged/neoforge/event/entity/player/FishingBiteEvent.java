package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class FishingBiteEvent extends Event {
    private final EntityPlayer entity;
    private final EntityFishHook hookEntity;
    private final net.minecraft.core.BlockPos pos;
    private final net.minecraft.world.level.material.FluidState fluid;
    private boolean allowed;
    public FishingBiteEvent(EntityPlayer entity, EntityFishHook hookEntity, net.minecraft.core.BlockPos pos, net.minecraft.world.level.material.FluidState fluid, boolean allowed) {
        this.entity = entity;
        this.hookEntity = hookEntity;
        this.pos = pos;
        this.fluid = fluid;
        this.allowed = allowed;
    }
    public EntityPlayer getEntity() { return entity; }
    public EntityFishHook getHookEntity() { return hookEntity; }
    public net.minecraft.core.BlockPos getPos() { return pos; }
    public net.minecraft.world.level.material.FluidState getFluid() { return fluid; }
    public boolean getAllowed() { return allowed; }
    public void setAllowed(boolean value) { allowed = value; }
}

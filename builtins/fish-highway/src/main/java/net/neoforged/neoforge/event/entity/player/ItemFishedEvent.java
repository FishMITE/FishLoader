package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class ItemFishedEvent extends Event implements ICancellableEvent {
    private final EntityPlayer entity;
    private final EntityFishHook hookEntity;
    private final ItemStack rod;
    private final java.util.List<ItemStack> drops;
    private int rodDamage;
    private int experience;
    public ItemFishedEvent(EntityPlayer entity, EntityFishHook hookEntity, ItemStack rod, java.util.List<ItemStack> drops, int rodDamage, int experience) {
        this.entity = entity;
        this.hookEntity = hookEntity;
        this.rod = rod;
        this.drops = drops;
        this.rodDamage = rodDamage;
        this.experience = experience;
    }
    public EntityPlayer getEntity() { return entity; }
    public EntityFishHook getHookEntity() { return hookEntity; }
    public ItemStack getRod() { return rod; }
    public java.util.List<ItemStack> getDrops() { return drops; }
    public int getRodDamage() { return rodDamage; }
    public void setRodDamage(int value) { rodDamage = value; }
    public int getExperience() { return experience; }
    public void setExperience(int value) { experience = value; }

    public void damageRodBy(int damage) {
        if (damage < 0) throw new IllegalArgumentException("Negative rod damage");
        setRodDamage(damage);
    }
}

package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class LivingEntityUseItemEvent extends Event {
    private final EntityPlayer entity;
    private final ItemStack item;
    private int duration;
    private ItemStack resultStack;
    public LivingEntityUseItemEvent(EntityPlayer entity, ItemStack item, int duration, ItemStack resultStack) {
        this.entity = entity;
        this.item = item;
        this.duration = duration;
        this.resultStack = resultStack;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getItem() { return item; }
    public int getDuration() { return duration; }
    public void setDuration(int value) { duration = value; }
    public ItemStack getResultStack() { return resultStack; }
    public void setResultStack(ItemStack value) { resultStack = value; }
    public static final class Start extends LivingEntityUseItemEvent implements ICancellableEvent {
        public Start(EntityPlayer entity, ItemStack item, int duration, ItemStack resultStack) {
            super(entity, item, duration, resultStack);
        }
    }
    public static final class Tick extends LivingEntityUseItemEvent implements ICancellableEvent {
        public Tick(EntityPlayer entity, ItemStack item, int duration, ItemStack resultStack) {
            super(entity, item, duration, resultStack);
        }
    }
    public static final class Stop extends LivingEntityUseItemEvent implements ICancellableEvent {
        public Stop(EntityPlayer entity, ItemStack item, int duration, ItemStack resultStack) {
            super(entity, item, duration, resultStack);
        }
    }
    public static final class Finish extends LivingEntityUseItemEvent {
        public Finish(EntityPlayer entity, ItemStack item, int duration, ItemStack resultStack) {
            super(entity, item, duration, resultStack);
        }
    }
}

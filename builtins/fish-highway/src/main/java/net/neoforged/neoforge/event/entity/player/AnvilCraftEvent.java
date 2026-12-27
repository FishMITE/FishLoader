package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public class AnvilCraftEvent extends Event implements ICancellableEvent {
    private final EntityPlayer entity;
    private final ItemStack left;
    private final ItemStack right;
    private final ItemStack output;
    private int anvilDamage;
    public AnvilCraftEvent(EntityPlayer entity, ItemStack left, ItemStack right, ItemStack output, int anvilDamage) {
        this.entity = entity;
        this.left = left;
        this.right = right;
        this.output = output;
        this.anvilDamage = anvilDamage;
    }
    public EntityPlayer getEntity() { return entity; }
    public ItemStack getLeft() { return left; }
    public ItemStack getRight() { return right; }
    public ItemStack getOutput() { return output; }
    public int getAnvilDamage() { return anvilDamage; }
    public void setAnvilDamage(int value) { anvilDamage = value; }

    public static final class Pre extends AnvilCraftEvent {
        public Pre(EntityPlayer player,ItemStack left,ItemStack right,ItemStack output,int damage) {
            super(player,left,right,output,damage);
        }
    }

    public static final class Post extends Event {
        private final Pre before;
        private final int count, damage;
        private final ItemStack remainder;
        public Post(Pre before,int count,int damage,ItemStack remainder) {
            this.before = before;
            this.count = count;
            this.damage = damage;
            this.remainder = remainder;
        }
        public EntityPlayer getEntity() { return before.getEntity(); }
        public ItemStack getLeft() { return before.getLeft(); }
        public ItemStack getRight() { return before.getRight(); }
        public ItemStack getOutput() { return before.getOutput(); }
        public int getMaterialCost() { return count; }
        public int getAnvilDamage() { return damage; }
        public ItemStack getRemainder() { return remainder; }
    }
}

package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public abstract class PlayerEvent extends LivingEvent {

    protected PlayerEvent(EntityPlayer entity) {
        super(entity);
    }

    @Override public EntityPlayer getEntity() { return (EntityPlayer) super.getEntity(); }

    public static final class ItemCraftedEvent extends PlayerEvent {
        private final ItemStack crafting;
        private final IInventory inventory;
        public ItemCraftedEvent(EntityPlayer player, ItemStack crafting, IInventory inventory) {
            super(player);
            this.crafting = crafting;
            this.inventory = inventory;
        }
        public ItemStack getCrafting() { return crafting; }
        public IInventory getInventory() { return inventory; }
    }

    public static final class ItemSmeltedEvent extends PlayerEvent {
        private final ItemStack smelting;
        public ItemSmeltedEvent(EntityPlayer player, ItemStack smelting) {
            super(player);
            this.smelting = smelting;
        }
        public ItemStack getSmelting() { return smelting; }
    }

    public static final class PlayerLoggedInEvent extends PlayerEvent {
        public PlayerLoggedInEvent(EntityPlayer value) { super(value); }
    }

    public static final class PlayerLoggedOutEvent extends PlayerEvent {
        public PlayerLoggedOutEvent(EntityPlayer value) { super(value); }
    }

    public static final class PlayerRespawnEvent extends PlayerEvent {
        private final boolean end;
        public PlayerRespawnEvent(EntityPlayer player, boolean end) {
            super(player);
            this.end = end;
        }
        public boolean isEndConquered() { return end; }
    }

    public static final class Clone extends PlayerEvent {
        private final EntityPlayer original;
        private final boolean death;
        public Clone(EntityPlayer player, EntityPlayer original, boolean death) {
            super(player);
            this.original = original;
            this.death = death;
        }
        public EntityPlayer getOriginal() { return original; }
        public boolean isWasDeath() { return death; }
    }

    public static final class PlayerChangedDimensionEvent extends PlayerEvent {
        private final int from, to;
        public PlayerChangedDimensionEvent(EntityPlayer player, int from, int to) {
            super(player);
            this.from = from;
            this.to = to;
        }
        public int getFrom() { return from; }
        public int getTo() { return to; }
    }
}

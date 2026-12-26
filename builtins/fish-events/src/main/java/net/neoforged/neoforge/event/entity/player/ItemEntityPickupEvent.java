package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class ItemEntityPickupEvent extends PlayerEvent {
    private final EntityItem item;
    protected ItemEntityPickupEvent(EntityPlayer player, EntityItem item) {
        super(player);
        this.item = item;
    }
    public EntityItem getItemEntity() { return item; }
    public EntityPlayer getPlayer() { return getEntity(); }

    public static final class Pre extends ItemEntityPickupEvent implements ICancellableEvent {
        public Pre(EntityPlayer player, EntityItem item) { super(player, item); }
    }

    public static final class Post extends ItemEntityPickupEvent {
        private final ItemStack original;
        public Post(EntityPlayer player, EntityItem item, ItemStack original) {
            super(player, item);
            this.original = original;
        }
        public ItemStack getOriginalStack() { return original; }
        public ItemStack getCurrentStack() { return getItemEntity().getEntityItem(); }
    }
}

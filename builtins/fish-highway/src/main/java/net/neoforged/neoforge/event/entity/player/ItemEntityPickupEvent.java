package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.Event;
import net.minecraft.util.TriState;

public abstract class ItemEntityPickupEvent extends Event {
    private final EntityPlayer player;
    private final EntityItem item;
    protected ItemEntityPickupEvent(EntityPlayer player, EntityItem item) {
        this.player = player;
        this.item = item;
    }
    public EntityItem getItemEntity() { return item; }
    public EntityPlayer getPlayer() { return player; }

    public static final class Pre extends ItemEntityPickupEvent {
        private TriState canPickup = TriState.DEFAULT;
        public TriState canPickup() { return canPickup; }
        public void setCanPickup(TriState value) { canPickup = java.util.Objects.requireNonNull(value); }
        public Pre(EntityPlayer player, EntityItem item) { super(player, item); }
    }

    public static final class Post extends ItemEntityPickupEvent {
        private final ItemStack original;
        public Post(EntityPlayer player, EntityItem item, ItemStack original) {
            super(player, item);
            this.original = original;
        }
        public ItemStack getOriginalStack() { return original.copy(); }
        public ItemStack getCurrentStack() { return getItemEntity().getEntityItem(); }
    }
}

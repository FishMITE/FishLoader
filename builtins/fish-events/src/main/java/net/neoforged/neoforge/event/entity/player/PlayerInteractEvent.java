package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class PlayerInteractEvent extends PlayerEvent implements ICancellableEvent {
    protected PlayerInteractEvent(EntityPlayer player) { super(player); }
    public World getLevel() { return getEntity().worldObj; }
    public ItemStack getItemStack() { return getEntity().getHeldItemStack(); }

    public static final class LeftClickBlock extends PlayerInteractEvent {
        private final int x, y, z;
        private final EnumFace face;
        public LeftClickBlock(EntityPlayer player, int x, int y, int z, EnumFace face) {
            super(player);
            this.x = x;
            this.y = y;
            this.z = z;
            this.face = face;
        }
        public int getX() { return x; }
        public int getY() { return y; }
        public int getZ() { return z; }
        public EnumFace getFace() { return face; }
    }

    public static final class RightClickBlock extends PlayerInteractEvent {
        private final RaycastCollision hit;
        public RightClickBlock(EntityPlayer player, RaycastCollision hit) {
            super(player);
            this.hit = hit;
        }
        public RaycastCollision getHitVec() { return hit; }
        public EnumFace getFace() { return hit.face_hit; }
    }

    public static final class RightClickItem extends PlayerInteractEvent {
        public RightClickItem(EntityPlayer player) { super(player); }
    }

    public static final class EntityInteract extends PlayerInteractEvent {
        private final Entity target;
        public EntityInteract(EntityPlayer player, Entity target) {
            super(player);
            this.target = target;
        }
        public Entity getTarget() { return target; }
    }
}

package net.neoforged.neoforge.event.entity.player;

import java.util.Objects;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;

public abstract class PlayerInteractEvent extends PlayerEvent {
    private final BlockPos pos;
    private final EnumFace face;

    protected PlayerInteractEvent(EntityPlayer player, BlockPos pos, EnumFace face) {
        super(player);
        this.pos = pos;
        this.face = face;
    }

    private static BlockPos position(Entity entity) {
        return new BlockPos((int)Math.floor(entity.posX), (int)Math.floor(entity.posY), (int)Math.floor(entity.posZ));
    }

    public InteractionHand getHand() { return InteractionHand.MAIN_HAND; }
    public World getLevel() { return getEntity().worldObj; }
    public ItemStack getItemStack() { return getEntity().getHeldItemStack(); }
    public BlockPos getPos() { return pos; }
    public EnumFace getFace() { return face; }
    public LogicalSide getSide() { return getLevel().isRemote ? LogicalSide.CLIENT : LogicalSide.SERVER; }

    public static final class LeftClickEmpty extends PlayerInteractEvent {
        public LeftClickEmpty(EntityPlayer player) { super(player, position(player), null); }
    }

    public static final class RightClickEmpty extends PlayerInteractEvent {
        public RightClickEmpty(EntityPlayer player) { super(player, position(player), null); }
    }

    public static final class LeftClickBlock extends PlayerInteractEvent implements ICancellableEvent {
        public enum Action { START, STOP, ABORT, CLIENT_HOLD }
        private final Action action;
        public LeftClickBlock(EntityPlayer player, BlockPos pos, EnumFace face, Action action) {
            super(player, pos, face);
            this.action = action;
        }
        public Action getAction() { return action; }
        private TriState useBlock = TriState.DEFAULT;
        private TriState useItem = TriState.DEFAULT;
        public TriState getUseBlock() { return useBlock; }
        public TriState getUseItem() { return useItem; }
        public void setUseBlock(TriState value) { useBlock = Objects.requireNonNull(value); }
        public void setUseItem(TriState value) { useItem = Objects.requireNonNull(value); }
        @Override public void setCanceled(boolean canceled) {
            ICancellableEvent.super.setCanceled(canceled);
            if (canceled) useBlock = useItem = TriState.FALSE;
        }
    }

    public static final class RightClickBlock extends PlayerInteractEvent implements ICancellableEvent {
        private final RaycastCollision hit;
        public RightClickBlock(EntityPlayer player, RaycastCollision hit) {
            super(player, new BlockPos(hit.block_hit_x, hit.block_hit_y, hit.block_hit_z), hit.face_hit);
            this.hit = hit;
        }
        public RaycastCollision getHitVec() { return hit; }
        private TriState useBlock = TriState.DEFAULT;
        private TriState useItem = TriState.DEFAULT;
        public TriState getUseBlock() { return useBlock; }
        public TriState getUseItem() { return useItem; }
        public void setUseBlock(TriState value) { useBlock = Objects.requireNonNull(value); }
        public void setUseItem(TriState value) { useItem = Objects.requireNonNull(value); }
        @Override public void setCanceled(boolean canceled) {
            ICancellableEvent.super.setCanceled(canceled);
            if (canceled) useBlock = useItem = TriState.FALSE;
        }
        private InteractionResult result = InteractionResult.PASS;
        public InteractionResult getCancellationResult() { return result; }
        public void setCancellationResult(InteractionResult value) { result = Objects.requireNonNull(value); }
    }

    public static final class RightClickItem extends PlayerInteractEvent implements ICancellableEvent {
        public RightClickItem(EntityPlayer player) { super(player, position(player), null); }
        private InteractionResult result = InteractionResult.PASS;
        public InteractionResult getCancellationResult() { return result; }
        public void setCancellationResult(InteractionResult value) { result = Objects.requireNonNull(value); }
    }

    public static final class EntityInteract extends PlayerInteractEvent implements ICancellableEvent {
        private final Entity target;
        private final Vec3 location;
        public EntityInteract(EntityPlayer player, Entity target, Vec3 location) {
            super(player, position(target), null);
            this.target = target;
            this.location = location;
        }
        public Entity getTarget() { return target; }
        public Vec3 getLocation() { return location; }
        private InteractionResult result = InteractionResult.PASS;
        public InteractionResult getCancellationResult() { return result; }
        public void setCancellationResult(InteractionResult value) { result = Objects.requireNonNull(value); }
    }
}

package net.neoforged.neoforge.common;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent;
import static net.neoforged.neoforge.common.ToolUseResult.*;

/** A single block hit. Only the current useOn call may commit a change. */
public final class ToolUseContext {
    private final EntityPlayer player;
    private final ItemStack stack;
    private final Item item;
    private final World world;
    private final BlockPos pos;
    private final BlockState state;
    private final EnumFace face;
    private final float x, y, z, partial;
    private boolean active = true;
    private boolean veto;
    private ToolUseResult result;

    private ToolUseContext(EntityPlayer player, RaycastCollision hit, float partial) {
        this.player = player;
        this.partial = partial;
        stack = player.getHeldItemStack();
        item = stack.getItem();
        world = player.worldObj;
        pos = new BlockPos(hit.block_hit_x, hit.block_hit_y, hit.block_hit_z);
        state = ((WorldBlockStateAccess) world).getBlockState(pos);
        face = hit.face_hit;
        x = hit.block_hit_offset_x;
        y = hit.block_hit_offset_y;
        z = hit.block_hit_offset_z;
    }

    public EntityPlayer getPlayer() { return player; }
    public ItemStack getItemInHand() { return stack; }
    public World getLevel() { return world; }
    public BlockPos getClickedPos() { return pos; }
    public BlockState getState() { return state; }
    public EnumFace getClickedFace() { return face; }
    public float getHitX() { return x; }
    public float getHitY() { return y; }
    public float getHitZ() { return z; }

    public static ToolUseResult dispatch(EntityPlayer player, RaycastCollision hit, float partial) {
        return dispatch(player, hit, partial, false);
    }

    public static ToolUseResult dispatch(EntityPlayer player, RaycastCollision hit, float partial, boolean first) {
        return Placement.use(player.worldObj,player,hit.face_hit,() -> invoke(player,hit,partial,first));
    }

    private static ToolUseResult invoke(EntityPlayer player, RaycastCollision hit, float partial, boolean first) {
        var context = new ToolUseContext(player, hit, partial);
        try {
            var response = first ? ((IItemStackExtension)(Object)context.stack).onItemUseFirst(context)
                    : ((IItemExtension) context.item).useOn(context);
            return context.result == null ? response : context.result;
        } finally {
            context.active = false;
        }
    }

    private boolean valid() {
        if (player.worldObj != world || !player.isEntityAlive() || player.getHeldItemStack() != stack
                || stack.getItem() != item || state.isAir()
                || !state.equals(((WorldBlockStateAccess) world).getBlockState(pos))) return false;
        int bx = pos.getX(), by = pos.getY(), bz = pos.getZ();
        if (!player.canMineAndEditBlock(bx, by, bz)) return false;
        float reach = player.getReach(state.block(), state.metadata());
        for (var point : player.getBlockReachFromPoints(partial))
            if (point.distanceTo(bx + .5, by + .5, bz + .5) <= reach) return true;
        return false;
    }

    public ToolUseResult tryModifyBlock(ItemAbility action, int wear) {
        if (!active) throw new IllegalStateException("Expired or repeated tool use");
        if (wear < 0) throw new IllegalArgumentException("Negative wear");
        active = false;
        var tool = (IItemStackExtension) (Object) stack;
        if (!tool.canPerformAction(action)) return result = PASS;
        result = DENY;
        if (!valid()) return DENY;
        veto = false;
        var next = state.getToolModifiedState(this, action, world.isRemote);
        if (veto) return DENY;
        if (!valid() || !tool.canPerformAction(action)) return DENY;
        if (next == null || state.equals(next)) return result = PASS;
        if (!world.isRemote) {
            if (!((WorldBlockStateAccess) world).setBlock(pos, next, 3)) return DENY;
            if (wear > 0 && player.getHeldItemStack() == stack && stack.getItem() == item)
                player.tryDamageHeldItem(DamageSource.generic, wear);
        }
        return result = SUCCESS;
    }

    public BlockState resolveModification(BlockState original, ItemAbility action, boolean simulate) {
        var event = NeoForge.EVENT_BUS.post(new BlockToolModificationEvent(original,this,action,simulate));
        if (event.isCanceled()) {
            veto = true;
            return null;
        }
        if (event.getFinalState() != original) return event.getFinalState();
        if (original.isAir() || !((IItemStackExtension)(Object)stack).canPerformAction(action)) return null;
        return ((net.neoforged.neoforge.common.extensions.IBlockExtension)original.getBlock())
                .getToolModifiedState(original,this,action,simulate);
    }
}

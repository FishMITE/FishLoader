package net.neoforged.neoforge.transfer.fluid;

import net.minecraft.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.material.*;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.EntityPlayer;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;

public final class FluidUtil {

    public static boolean tryPickupFluid(ResourceHandler<FluidResource> destination, World w, BlockPos p) {
        return exchange(destination,w,p,null,false,false);
    }
    public static boolean tryPlaceFluid(ResourceHandler<FluidResource> source, World w, BlockPos p, FlowingFluid fluid) {
        return exchange(source,w,p,java.util.Objects.requireNonNull(fluid),false,true);
    }
    static boolean pour(ResourceHandler<FluidResource> source, World w, BlockPos p, FlowingFluid fluid) {
        return exchange(source,w,p,fluid,false,false);
    }
    private static boolean exchange(ResourceHandler<FluidResource> handler, World w, BlockPos p,
                                    FlowingFluid placed, boolean creative, boolean source) {
        int x=p.getX(), y=p.getY(), z=p.getZ();
        if (w.isRemote || !w.blockExists(x,y,z) || Transaction.getCurrentOpenedTransaction()!=null) return false;
        var world=(WorldBlockStateAccess)w;
        var old=world.getBlockState(p);
        var state=old.getFluidState();
        boolean pickup=placed==null;
        if (pickup && (!state.isSource() || !(state.getType() instanceof FlowingFluid))) return false;
        if (!pickup && !state.isEmpty()) return false;
        var placement = pickup ? null : source ? placed.getSource() : placed.getPour();
        var next=pickup ? old.block() instanceof BucketPickup container ? container.afterPickup(old)
                : old.block() instanceof LiquidBlock ? net.minecraft.world.level.block.state.BlockState.AIR : null
                : old.block() instanceof LiquidBlockContainer container ? source ? container.withLiquid(old,placement) : null
                : old.isAir() ? placement.createLegacyBlock() : null;
        if (next==null || next.equals(old) || (pickup ? !next.getFluidState().isEmpty()
                : !next.getFluidState().equals(placement))) return false;
        var resource=FluidResource.of(pickup ? state.getType() : placed);
        try (var tx=Transaction.openRoot()) {
            if (!creative && (handler==null || (pickup ? handler.insert(resource,1000,tx)
                    : handler.extract(resource,1000,tx))!=1000)) return false;
            if (!old.equals(world.getBlockState(p))) return false;
            if (!pickup && placed.settings.evaporates() && w.provider.isHellWorld)
                w.blockFX(net.minecraft.EnumBlockFX.steam,x,y,z);
            else if (!world.setBlock(p,next,3)) return false;
            tx.commit();
            return true;
        }
    }
    /** Null passes control to the original item. */
    public static Boolean useBucket(EntityPlayer player, float partial) {
        return useBucket(player,partial,false);
    }
    public static Boolean useBucket(EntityPlayer player, float partial, boolean ctrl) {
        var stack=player.getHeldItemStack();
        var item=stack.getItem();
        var content=BucketResourceHandler.contents(stack);
        boolean empty=BucketResourceHandler.empty(item);
        if (!empty && !(content instanceof FlowingFluid) && !(item instanceof net.minecraft.ItemBucket)) return null;
        var hit=player.getSelectedObject(partial,true);
        if (hit==null || !hit.isBlock()) return null;
        var w=player.worldObj;
        var p=new BlockPos(hit.block_hit_x,hit.block_hit_y,hit.block_hit_z);
        if (!w.blockExists(p.getX(),p.getY(),p.getZ())) return false;
        var access=(WorldBlockStateAccess)w;
        var target=access.getBlockState(p);
        if (!(content instanceof FlowingFluid) && target.block() instanceof net.minecraft.BlockFluid
                && !(target.block() instanceof LiquidBlock)) return null;
        if (!(target.getFluidState().getType() instanceof FlowingFluid)
                && !(target.block() instanceof LiquidBlockContainer)
                && (empty || !target.isAir())) {
            p=new BlockPos(hit.neighbor_block_x,hit.neighbor_block_y,hit.neighbor_block_z);
            if (!w.blockExists(p.getX(),p.getY(),p.getZ())) return content==null ? null : false;
            target=access.getBlockState(p);
        }
        if (!(content instanceof FlowingFluid) && !(target.getFluidState().getType() instanceof FlowingFluid))
            return null;
        if (!empty && !(content instanceof FlowingFluid)) return false;
        if (empty && !(target.getFluidState().getType() instanceof FlowingFluid)) return false;
        if (!player.canPlayerEdit(p.getX(),p.getY(),p.getZ(),stack)) return false;
        if (w.isRemote) return true;
        var held=ItemAccess.forPlayerInteraction(player, InteractionHand.MAIN_HAND).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (empty && (held==null || !held.isValid(0,FluidResource.of(target.getFluidState().getType())))) return false;
        boolean creative = player.inCreativeMode();
        boolean source = !empty && net.minecraft.ItemBucket.shouldContainedLiquidBePlacedAsSourceBlock(player,ctrl);
        boolean success = exchange(held,w,p,(FlowingFluid)content,creative,source);
        if (success && source && !creative && !(content.settings.evaporates() && w.provider.isHellWorld))
            player.addExperience(-100);
        return success;
    }

    private FluidUtil() {}

    public static FluidStack getStack(ResourceHandler<FluidResource> handler, int index) {
        return handler.getResource(index).toStack(handler.getAmountAsInt(index));
    }

    public static FluidStack getFirstStackContained(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) return FluidStack.EMPTY;
        var handler = ItemAccess.forStack(stack.copy()).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (handler != null) for (int i = 0; i < handler.size(); i++) {
            var found = getStack(handler, i);
            if (!found.isEmpty()) return found;
        }
        return FluidStack.EMPTY;
    }

    public static boolean interactWithFluidHandler(EntityPlayer player, InteractionHand hand, World world, BlockPos pos,
                                                   Direction side, TransactionContext tx) {
        if (world.isRemote || player.worldObj != world || !world.blockExists(pos.getX(),pos.getY(),pos.getZ())) return false;
        var handler = Capabilities.Fluid.BLOCK.getCapability(world, pos, null, null, side);
        return handler != null && interactWithFluidHandler(ItemAccess.forPlayerInteraction(player, hand), handler, tx);
    }

    /** Fill one held container first, otherwise drain it into the target. */
    public static boolean interactWithFluidHandler(ItemAccess access, ResourceHandler<FluidResource> target,
                                                   TransactionContext tx) {
        var held = access.oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (held == null) return false;
        return ResourceHandlerUtil.moveFirst(target, held, r -> true, Integer.MAX_VALUE, tx) != null
                || ResourceHandlerUtil.moveFirst(held, target, r -> true, Integer.MAX_VALUE, tx) != null;
    }
}

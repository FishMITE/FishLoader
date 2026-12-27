package net.neoforged.neoforge.transfer.fluid;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;

public final class FluidDispenser extends BehaviorDefaultDispenseItem {
    @Override public ItemStack dispenseStack(IBlockSource src,ItemStack stack) {
        var result=attempt(src,stack);
        return result==null ? super.dispenseStack(src,stack) : result;
    }

    public static ItemStack attempt(IBlockSource src,ItemStack stack) {
        var side=BlockDispenser.getFacing(src.getBlockMetadata());
        var p=new BlockPos(src.getXInt()+side.getFrontOffsetX(),src.getYInt()+side.getFrontOffsetY(),
                src.getZInt()+side.getFrontOffsetZ());
        var w=src.getWorld();
        var fluid=BucketResourceHandler.contents(stack.getItem());
        if (!(fluid instanceof FlowingFluid) && !(FluidState.read(w,p).getType() instanceof FlowingFluid))
            return null;
        var slots=new ItemStacksResourceHandler(java.util.List.of(stack.copy()));
        var container=ItemAccess.forHandlerIndexStrict(slots,0).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (container==null) return stack;
        boolean changed=fluid instanceof FlowingFluid flowing ? FluidUtil.tryPlaceFluid(container,w,p,flowing)
                : BucketResourceHandler.empty(stack.getItem()) && FluidUtil.tryPickupFluid(container,w,p);
        return changed ? slots.getResource(0).toStack(slots.getAmountAsInt(0)) : stack;
    }
}

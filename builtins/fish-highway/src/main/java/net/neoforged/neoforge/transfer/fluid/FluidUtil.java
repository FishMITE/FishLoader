package net.neoforged.neoforge.transfer.fluid;

import net.minecraft.ItemStack;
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

    public static boolean interactWithFluidHandler(EntityPlayer player, World world, BlockPos pos,
                                                   Direction side, TransactionContext tx) {
        if (world.isRemote || player.worldObj != world) return false;
        var handler = Capabilities.Fluid.BLOCK.getCapability(world, pos, null, null, side);
        return handler != null && interactWithFluidHandler(ItemAccess.forPlayerInteraction(player), handler, tx);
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

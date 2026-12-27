package example;

import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.transfer.item.*;
import net.neoforged.neoforge.transfer.fluid.*;
import net.neoforged.neoforge.transfer.energy.*;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.world.level.material.Fluids;

final class AttachmentApi {
    static ResourceHandlerSlot transfer(net.minecraft.ItemStack stack) {
        AttachmentType<SimpleEnergyHandler> battery = AttachmentType.serializable(() -> new SimpleEnergyHandler(500)).build();
        var items = new ItemStacksResourceHandler(2);
        var tanks = new FluidStacksResourceHandler(1, 1000);
        try (var tx = Transaction.openRoot()) {
            if (items.insert(ItemResource.of(stack), 1, tx) == 1
                    && tanks.insert(FluidResource.of(Fluids.WATER), 1000, tx) == 1000) tx.commit();
        }
        return new ResourceHandlerSlot(items, items::set, 0, 0, 0);
    }

    static int capabilities(net.minecraft.Entity entity, net.minecraft.World world, net.minecraft.ItemStack stack,
                            net.minecraft.core.BlockPos pos, BlockCapability<Integer, Void> block,
                            EntityCapability<Integer, Void> mob, ItemCapability<Integer, Void> item) {
        world.invalidateCapabilities(pos);
        return world.getCapability(block, pos) + entity.getCapability(mob) + stack.getCapability(item);
    }

    static int attachmentApi(net.minecraft.Entity entity, net.minecraft.World world,
                             net.minecraft.Chunk chunk, net.minecraft.TileEntity tile,
                             net.neoforged.neoforge.attachment.AttachmentType<Integer> type) {
        return entity.getData(type) + world.getData(type) + chunk.getData(type) + tile.getData(type)
                + world.getSessionData().getData(type);
    }
}

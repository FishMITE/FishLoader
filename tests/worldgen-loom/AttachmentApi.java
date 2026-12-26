package example;

import net.neoforged.neoforge.capabilities.*;

final class AttachmentApi {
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

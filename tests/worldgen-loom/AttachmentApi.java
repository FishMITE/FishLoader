package example;

final class AttachmentApi {
    static int attachmentApi(net.minecraft.Entity entity, net.minecraft.World world,
                             net.minecraft.Chunk chunk, net.minecraft.TileEntity tile,
                             net.neoforged.neoforge.attachment.AttachmentType<Integer> type) {
        return entity.getData(type) + world.getData(type) + chunk.getData(type) + tile.getData(type)
                + world.getSessionData().getData(type);
    }
}

package net.neoforged.neoforge.common.extensions;

import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.model.data.ModelData;

public interface IBlockEntityExtension {
    default NBTTagCompound getPersistentData() {
        return ((org.moddedmite.fishloader.builtin.highway.game.attachment.PersistentData)this).highway$persistentData();
    }

    default void onLoad() { requestModelDataUpdate(); }
    /** Called when a loaded instance is discarded, including replacement by a restored copy. */
    default void onRemoved() {}
    default void onChunkUnloaded() {}

    default void requestModelDataUpdate() {
        var tile = (TileEntity)this;
        var world = tile.getWorldObj();
        if (world != null && world.isRemote && !tile.isInvalid())
            org.moddedmite.fishloader.builtin.highway.game.client.model.ModelRefresh.request(
                    world,tile.xCoord,tile.yCoord,tile.zCoord);
    }

    default void invalidateCapabilities() {
        var tile = (TileEntity)this;
        if (tile.hasWorldObj()) ((ILevelExtension)tile.getWorldObj()).invalidateCapabilities(
                new BlockPos(tile.xCoord, tile.yCoord, tile.zCoord));
    }

    default void handleUpdateTag(NBTTagCompound tag) {
        ((TileEntity)this).readFromNBT(tag);
        invalidateCapabilities();
        requestModelDataUpdate();
    }

    default ModelData getModelData() { return ModelData.EMPTY; }

    default void onDataPacket(net.minecraft.Packet132TileEntityData packet, NBTTagCompound tag) {
        handleUpdateTag(tag);
    }
}

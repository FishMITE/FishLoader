package net.neoforged.neoforge.common.extensions;

import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.model.data.ModelData;

import net.minecraft.core.component.*;
import org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents;

public interface IBlockEntityExtension extends MutableDataComponentHolder {
    default void collectImplicitComponents(DataComponentMap.Builder output) {}
    default void applyImplicitComponents(DataComponentMap input) {}
    /** Call after directly changing a field exposed by collectImplicitComponents. */
    default void syncImplicitComponents() {
        ((WorldComponents.Carrier)this).highway$worldComponents().syncImplicitComponents();
    }
    default boolean canApplyComponent(DataComponentType<?> type) { return type.worldWritable(); }

    @Override default DataComponentMap highway$view() {
        return ((WorldComponents.Carrier)this).highway$worldComponents().view();
    }
    @Override default PatchedDataComponentMap highway$mutable() {
        return ((WorldComponents.Carrier)this).highway$worldComponents().mutable();
    }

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

    enum DropCause { PLAYER, MACHINE, EXPLOSION }

    /** Override to keep the native spill policy for a particular destruction path. */
    default boolean carryInventory(DropCause cause, boolean portable) {
        return portable && cause != DropCause.EXPLOSION;
    }

    /** Wrap the machine's entire remove-and-emit operation, including its failure path. */
    default int harvestWithComponents(java.util.function.IntSupplier operation) {
        var tile = (TileEntity)this;
        return WorldComponents.harvest(tile, DropCause.MACHINE, operation);
    }
}

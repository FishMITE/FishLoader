package net.minecraft.world.level.block;

import net.minecraft.Block;
import net.minecraft.ITileEntityProvider;
import net.minecraft.TileEntity;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

/** Opt in at construction time so R196 recognizes a provider even before type registration. */
public interface EntityBlock extends ITileEntityProvider {
    @Override
    default TileEntity createNewTileEntity(World world) {
        Block block = (Block) this;
        return Highway.getBlockEntityType(block).orElseThrow(() ->
                new IllegalStateException("No block entity type for " + block.getDescriptionId())).create();
    }
}

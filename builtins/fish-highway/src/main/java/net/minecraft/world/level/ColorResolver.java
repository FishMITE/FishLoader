package net.minecraft.world.level;

import net.minecraft.BiomeGenBase;
import net.minecraft.IBlockAccess;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** A registered resolver can be supplied directly as a block tint source. */
@FunctionalInterface
public interface ColorResolver extends RegisterColorHandlersEvent.BlockTint {
    int getColor(BiomeGenBase biome, double x, double z);

    @Override default int color(IBlockAccess view, int x, int y, int z) {
        return RegisterColorHandlersEvent.ColorResolvers.getBlockTint(view, x, z, this);
    }
}

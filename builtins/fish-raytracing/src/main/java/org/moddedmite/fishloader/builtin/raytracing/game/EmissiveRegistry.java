package org.moddedmite.fishloader.builtin.raytracing.game;

import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.raytracing.scene.LightGrid;
import org.moddedmite.fishloader.builtin.raytracing.scene.VoxelPage;

/** Resolve registered, lit blocks before classifying their occupancy (including opaque lamps). */
final class EmissiveRegistry {
    private static int material(Block b) {
        if (b == Block.torchWood) return LightGrid.TORCH;
        if (b == Block.torchRedstoneActive || b == Block.oreRedstoneGlowing) return LightGrid.REDSTONE;
        if (b == Block.lavaStill || b == Block.lavaMoving) return LightGrid.LAVA;
        if (b == Block.fire) return LightGrid.FIRE;
        if (b == Block.glowStone) return LightGrid.GLOW;
        if (b == Block.pumpkinLantern) return LightGrid.LANTERN;
        if (b == Block.furnaceBurning || b == Block.furnaceClayBurning || b == Block.furnaceSandstoneBurning
                || b == Block.furnaceObsidianBurning || b == Block.furnaceNetherrackBurning
                || b == Block.furnaceHardenedClayBurning) return LightGrid.FURNACE;
        if (b == Block.redstoneLampActive) return LightGrid.LAMP;
        return LightGrid.GENERIC;
    }

    static void record(VoxelPage page, Block block, int x, int y, int z, int meta) {
        boolean torch = block == Block.torchWood || block == Block.torchRedstoneActive;
        page.emit(x, y, z, torch ? meta : 0, Block.lightValue[block.blockID], material(block));
    }
}

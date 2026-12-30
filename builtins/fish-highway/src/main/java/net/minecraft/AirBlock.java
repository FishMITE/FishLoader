package net.minecraft;

import net.minecraft.world.level.block.state.BlockBehaviour;

public class AirBlock extends Block {
    public AirBlock(BlockBehaviour.Properties properties) {
        super(properties);
        disableStats();
        setBlockBoundsForAllThreads(0, 0, 0, 0, 0, 0);
    }

    @Override public boolean isAlwaysReplaceable() { return true; }
    @Override public Object getCollisionBounds(World world, int x, int y, int z, Entity entity) { return null; }
    @Override public Object getRenderBounds(World world, int x, int y, int z, Entity entity) { return null; }
    @Override public int getRenderType() { return -1; }
    @Override public boolean isSolid(boolean[] values, int metadata) { return false; }
    @Override public boolean isStandardFormCube(boolean[] values, int metadata) { return false; }
    @Override public boolean blocksPrecipitation(boolean[] values, int metadata) { return false; }
    @Override public boolean blocksFluids(boolean[] values, int metadata) { return false; }
}

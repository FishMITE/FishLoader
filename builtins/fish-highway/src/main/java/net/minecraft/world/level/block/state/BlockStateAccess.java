package net.minecraft.world.level.block.state;

/** State access implemented on game Block instances by fish-highway. */
public interface BlockStateAccess {
    BlockState defaultBlockState();
    void registerDefaultState(BlockState state);
    StateDefinition<?, ?> getStateDefinition();
}

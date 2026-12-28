package org.moddedmite.fishloader.builtin.highway.game.block;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.BlockStateAccess;

/** Access to R196's post-construction passes for blocks created after Block.<clinit>. */
public interface BlockInitialization extends BlockStateAccess {
    String getDescriptionId();
    void highway$properties(float hardness, float resistance, int light, boolean randomTicks);
    void highway$growBlocks(int size);
    void highway$initializeBlock();
    void highway$initializeBrightness();
    void highway$stateDefinition(Property<?>[] properties, Property<?>[] extended);
    @Override StateDefinition<?, ?> getStateDefinition();
}

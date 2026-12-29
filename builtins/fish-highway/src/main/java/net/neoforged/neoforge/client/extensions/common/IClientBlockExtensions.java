package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.Block;
import net.minecraft.EffectRenderer;
import net.minecraft.EnumFace;
import net.minecraft.World;
import net.minecraft.world.level.block.state.BlockState;

public interface IClientBlockExtensions {
    static IClientBlockExtensions of(BlockState state) { return of(state.getBlock()); }
    static IClientBlockExtensions of(Block value) { return RegisterClientExtensionsEvent.BLOCKS.get(value); }

    default boolean addHitEffects(World world, int x, int y, int z, EnumFace face, EffectRenderer renderer) {
        return false;
    }
    default boolean addDestroyEffects(World world, int x, int y, int z, int metadata, EffectRenderer renderer) {
        return false;
    }
}

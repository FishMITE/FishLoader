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

    default void collectDynamicTintValues(BlockState state, net.minecraft.IBlockAccess level,
            net.minecraft.core.BlockPos pos, java.util.List<Integer> colors) {}

    default boolean playHitSound(BlockState state, World world, net.minecraft.core.BlockPos pos, EnumFace face,
            net.minecraft.SoundManager manager) { return false; }
    default boolean playBreakSound(BlockState state, World world, net.minecraft.core.BlockPos pos) { return false; }
    default net.minecraft.Vec3 getFogColor(BlockState state, World world, net.minecraft.core.BlockPos pos,
            net.minecraft.Entity entity, net.minecraft.Vec3 original, float partialTick) { return original; }
}

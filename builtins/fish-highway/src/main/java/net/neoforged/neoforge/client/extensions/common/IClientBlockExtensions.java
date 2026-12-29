package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.Block;
import net.neoforged.neoforge.client.event.ModelEvent.Geometry;
import net.neoforged.neoforge.model.data.ModelData;
import net.minecraft.EffectRenderer;
import net.minecraft.EnumFace;
import net.minecraft.World;
import net.minecraft.world.level.block.state.BlockState;

public interface IClientBlockExtensions {
    static IClientBlockExtensions of(BlockState state) { return of(state.getBlock()); }
    static IClientBlockExtensions of(Block value) { return RegisterClientExtensionsEvent.BLOCKS.get(value); }

    static boolean registered(Block block) { return RegisterClientExtensionsEvent.BLOCKS.contains(block); }

    /** Quads index the current baked model's sprites. The view is null for inventory rendering. */
    default Geometry getGeometry(BlockState state, net.minecraft.IBlockAccess view, net.minecraft.core.BlockPos pos,
            ModelData data, boolean inventory, Geometry original) { return original; }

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

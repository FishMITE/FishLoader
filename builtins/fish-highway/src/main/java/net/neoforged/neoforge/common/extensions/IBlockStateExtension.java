package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.PathType;
import net.neoforged.neoforge.model.data.ModelData;
import net.minecraft.util.TriState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.block.state.BlockState;

public interface IBlockStateExtension extends net.minecraft.core.TypedInstance<Block> {
    @Override
    default net.minecraft.core.Holder<Block> typeHolder() {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.wrapAsHolder(state().block());
    }

    private BlockState state() { return (BlockState)this; }
    private IBlockExtension owner() { return (IBlockExtension)state().block(); }

    default float getFriction(IBlockAccess level, BlockPos pos, Entity entity) {
        return state().isAir() ? 0.6F : owner().getFriction(state(), level, pos, entity);
    }

    default int getLightEmission(IBlockAccess level, BlockPos pos) {
        return state().isAir() ? 0 : owner().getLightEmission(state(), level, pos);
    }

    default boolean hasDynamicLightEmission() {
        return state().isAir() ? false : owner().hasDynamicLightEmission(state());
    }

    default boolean isLadder(IBlockAccess level, BlockPos pos, EntityLivingBase entity) {
        return state().isAir() ? false : owner().isLadder(state(), level, pos, entity);
    }

    default boolean isFertile(IBlockAccess level, BlockPos pos) {
        return state().isAir() ? false : owner().isFertile(state(), level, pos);
    }

    default TriState canSustainPlant(IBlockAccess level, BlockPos pos, EnumFace face, BlockState plant) {
        return state().isAir() ? TriState.DEFAULT : owner().canSustainPlant(state(), level, pos, face, plant);
    }

    default boolean canHarvestBlock(World level, BlockPos pos, EntityPlayer player) {
        return state().isAir() ? false : owner().canHarvestBlock(state(), level, pos, player);
    }

    default boolean onDestroyedByPlayer(World level, BlockPos pos, EntityPlayer player, ItemStack tool, boolean harvest, FluidState fluid) {
        return state().isAir() ? false : owner().onDestroyedByPlayer(state(), level, pos, player, tool, harvest, fluid);
    }

    default float getExplosionResistance(World level, BlockPos pos, Explosion explosion) {
        return state().isAir() ? 0 : owner().getExplosionResistance(state(), level, pos, explosion);
    }

    default boolean canDropFromExplosion(World level, BlockPos pos, Explosion explosion) {
        return state().isAir() ? false : owner().canDropFromExplosion(state(), level, pos, explosion);
    }

    default void onBlockExploded(World level, BlockPos pos, Explosion explosion) {
        if (!state().isAir()) owner().onBlockExploded(state(), level, pos, explosion);
    }

    default int getBurnOdds(IBlockAccess level, BlockPos pos, EnumFace face) {
        return state().isAir() ? 0 : owner().getBurnOdds(state(), level, pos, face);
    }

    default int getIgniteOdds(IBlockAccess level, BlockPos pos, EnumFace face) {
        return state().isAir() ? 0 : owner().getIgniteOdds(state(), level, pos, face);
    }

    default boolean isFlammable(IBlockAccess level, BlockPos pos, EnumFace face) {
        return state().isAir() ? false : owner().isFlammable(state(), level, pos, face);
    }

    default boolean isBurning(IBlockAccess level, BlockPos pos) {
        return state().isAir() ? false : owner().isBurning(state(), level, pos);
    }

    default void onBlockStateChange(World level, BlockPos pos, BlockState previous) {
        if (!state().isAir()) owner().onBlockStateChange(level, pos, previous, state());
    }

    default ModelData getModelData(IBlockAccess level, BlockPos pos) {
        return state().isAir() ? ModelData.EMPTY : owner().getModelData(state(), level, pos);
    }

    default StepSound getSounds(IBlockAccess level, BlockPos pos, Entity entity) {
        return state().isAir() ? null : owner().getSounds(state(), level, pos, entity);
    }

    default int getPistonPushReaction() {
        return state().isAir() ? 0 : owner().getPistonPushReaction(state());
    }

    default ItemStack getCloneItemStack(BlockPos pos, World level, boolean includeData, EntityPlayer player) {
        return state().isAir() ? null : owner().getCloneItemStack(state(), pos, level, includeData, player);
    }

    default boolean canMoveBlockEntity(net.minecraft.World world, net.minecraft.core.BlockPos pos) {
        return !state().isAir() && owner().canMoveBlockEntity(state(), world, pos);
    }

    default PathType getBlockPathType(IBlockAccess level, BlockPos pos, Entity entity) {
        return state().isAir() ? null : owner().getBlockPathType(state(), level, pos, entity);
    }

    default PathType getAdjacentBlockPathType(IBlockAccess level, BlockPos pos, Entity entity, PathType original) {
        return state().isAir() ? original : owner().getAdjacentBlockPathType(state(), level, pos, entity, original);
    }

    default int getExpDrop(World level, BlockPos pos, TileEntity tile, Entity breaker, ItemStack tool) {
        return state().isAir() ? 0 : owner().getExpDrop(state(), level, pos, tile, breaker, tool);
    }

    default float getEnchantPowerBonus(IBlockAccess level, BlockPos pos) {
        return state().isAir() ? 0F : owner().getEnchantPowerBonus(state(), level, pos);
    }

    default ChunkCoordinates getRespawnPosition(World level, BlockPos pos, boolean forced) {
        return state().isAir() ? null : owner().getRespawnPosition(state(), level, pos, forced);
    }

    default boolean shouldCheckWeakPower(World level, BlockPos pos, EnumFace side) {
        return state().isAir() ? false : owner().shouldCheckWeakPower(state(), level, pos, side);
    }

    default boolean canConnectRedstone(IBlockAccess level, BlockPos pos, int direction) {
        return state().isAir() ? false : owner().canConnectRedstone(state(), level, pos, direction);
    }

    default boolean supportsExternalFaceHiding() {
        return state().isAir() ? false : owner().supportsExternalFaceHiding(state());
    }

    default boolean hidesNeighborFace(IBlockAccess level, BlockPos pos, BlockState neighbor, EnumFace face) {
        return state().isAir() ? false : owner().hidesNeighborFace(level, pos, state(), neighbor, face);
    }

    default BlockState getAppearance(IBlockAccess level, BlockPos pos, EnumFace side, BlockState query, BlockPos queryPos) {
        return state().isAir() ? state() : owner().getAppearance(state(), level, pos, side, query, queryPos);
    }
}

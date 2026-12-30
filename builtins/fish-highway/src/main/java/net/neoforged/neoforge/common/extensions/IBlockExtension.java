package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.PathType;
import net.neoforged.neoforge.model.data.ModelData;
import net.minecraft.util.TriState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.ToolUseContext;

public interface IBlockExtension {
    default net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return net.minecraft.world.level.material.FluidState.of(state.block(), state.metadata());
    }
    /** Compute a candidate without mutating the world or stack. */
    default BlockState getToolModifiedState(BlockState state, ToolUseContext context,
                                            ItemAbility action, boolean simulate) {
        if (action == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_DOUSE
                && (this == Block.fire || this == Block.spark)) return BlockState.AIR;
        return null;
    }

    default float getFriction(BlockState state, IBlockAccess level, BlockPos pos, Entity entity) {
        return ((Block)this).slipperiness;
    }

    default int getLightEmission(BlockState state, IBlockAccess level, BlockPos pos) {
        return Block.lightValue[((Block)this).blockID];
    }

    default boolean hasDynamicLightEmission(BlockState state) {
        return false;
    }

    default boolean isLadder(BlockState state, IBlockAccess level, BlockPos pos, EntityLivingBase entity) {
        return this == Block.ladder || state.block() == Block.vine;
    }

    default boolean isFertile(BlockState state, IBlockAccess level, BlockPos pos) {
        return state.block() instanceof BlockFarmland && (BlockFarmland.getWetness(state.metadata()) > 0
                || BlockFarmland.isFertilized(state.metadata()));
    }

    default TriState canSustainPlant(BlockState state, IBlockAccess level, BlockPos pos, EnumFace face, BlockState plant) {
        return TriState.DEFAULT;
    }

    default boolean canHarvestBlock(BlockState state, World level, BlockPos pos, EntityPlayer player) {
        return ((IPlayerExtension)player).hasCorrectToolForDrops(state, level, pos);
    }

    default boolean onDestroyedByPlayer(BlockState state, World level, BlockPos pos, EntityPlayer player, ItemStack tool, boolean harvest, FluidState fluid) {
        return level.setBlockToAir(pos.getX(), pos.getY(), pos.getZ());
    }

    default float getExplosionResistance(BlockState state, World level, BlockPos pos, Explosion explosion) {
        return ((Block)this).getExplosionResistance(explosion);
    }

    default boolean canDropFromExplosion(BlockState state, World level, BlockPos pos, Explosion explosion) {
        return ((Block)this).canDropFromExplosion(explosion);
    }

    default void onBlockExploded(BlockState state, World level, BlockPos pos, Explosion explosion) {
        level.setBlock(pos.getX(), pos.getY(), pos.getZ(), 0, 0, 3);
        ((Block)this).onBlockDestroyedByExplosion(level, pos.getX(), pos.getY(), pos.getZ(), explosion);
    }

    default int getBurnOdds(BlockState state, IBlockAccess level, BlockPos pos, EnumFace face) {
        var value = fireOdds();
        return value == null ? 0 : value.burnOdds();
    }

    default int getIgniteOdds(BlockState state, IBlockAccess level, BlockPos pos, EnumFace face) {
        var value = fireOdds();
        return value == null ? 0 : value.igniteOdds();
    }

    default boolean isFlammable(BlockState state, IBlockAccess level, BlockPos pos, EnumFace face) {
        return getBurnOdds(state, level, pos, face) > 0;
    }

    default boolean isBurning(BlockState state, IBlockAccess level, BlockPos pos) {
        return this == Block.fire || ((Block)this).blockMaterial == Material.lava;
    }

    private net.neoforged.neoforge.registries.datamaps.builtin.Flammable fireOdds() {
        int id = ((Block)this).blockID;
        var value = org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps.fire(id);
        return value != null ? value : ((org.moddedmite.fishloader.builtin.highway.game.block.FireTables)
                (Object)Block.fire).highway$defaults(id);
    }

    default void onBlockStateChange(World level, BlockPos pos, BlockState previous, BlockState current) {}

    default ModelData getModelData(BlockState state, IBlockAccess level, BlockPos pos) {
        if (!(state.block() instanceof ITileEntityProvider)) return ModelData.EMPTY;
        var tile = level.getBlockTileEntity(pos.getX(), pos.getY(), pos.getZ());
        return tile == null || tile.isInvalid() ? ModelData.EMPTY : ((IBlockEntityExtension)tile).getModelData();
    }

    /** Select the registered visual state. A null face requests the complete mesh. */
    default BlockState getModelState(BlockState state, ModelData data, EnumFace face) { return state; }

    default StepSound getSounds(BlockState state, IBlockAccess level, BlockPos pos, Entity entity) {
        return state.block().stepSound;
    }

    default int getPistonPushReaction(BlockState state) { return state.block().getMobilityFlag(); }

    default ItemStack getCloneItemStack(BlockState state, BlockPos pos, World level, boolean includeData, EntityPlayer player) {
        int id = state.block().idPicked(level, pos.getX(), pos.getY(), pos.getZ());
        if (id <= 0 || id >= Item.itemsList.length || Item.itemsList[id] == null) return null;
        var copy = org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState.capture(
                new ItemStack(Item.itemsList[id], 1, state.block().getItemSubtype(state.metadata())), state);
        if (!includeData || player == null || !player.inCreativeMode()) return copy;
        return org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.pick(
                level.getBlockTileEntity(pos.getX(), pos.getY(), pos.getZ()), copy,
                player instanceof net.minecraft.ServerPlayer server
                        && net.minecraft.server.permissions.PermissionResolver.hasDev(server));
    }

    /** Opt in only if the block entity can be recreated from persistent NBT at a new position. */
    default boolean canMoveBlockEntity(BlockState state, World world, BlockPos pos) { return false; }

    /** Return null to keep native collision, door and fluid rules. */
    default PathType getBlockPathType(BlockState state, IBlockAccess level, BlockPos pos, Entity entity) {
        return null;
    }

    default PathType getAdjacentBlockPathType(BlockState state, IBlockAccess level, BlockPos pos, Entity entity, PathType original) {
        return original;
    }

    /** -1 keeps native per-item XP. A nonnegative value replaces the entire harvest reward. */
    default int getExpDrop(BlockState state, World level, BlockPos pos, TileEntity tile, Entity breaker, ItemStack tool) {
        return -1;
    }

    default float getEnchantPowerBonus(BlockState state, IBlockAccess level, BlockPos pos) {
        return state.block() == Block.bookShelf ? 1F : 0F;
    }

    /** Return null to continue native bed and forced-spawn checks. */
    default ChunkCoordinates getRespawnPosition(BlockState state, World level, BlockPos pos, boolean forced) {
        return null;
    }

    default boolean shouldCheckWeakPower(BlockState state, World level, BlockPos pos, EnumFace side) {
        return level.isBlockNormalCube(pos.getX(), pos.getY(), pos.getZ());
    }

    /** R196 horizontal wire direction, or -1 for a vertical query. */
    default boolean canConnectRedstone(BlockState state, IBlockAccess level, BlockPos pos, int direction) {
        return direction != -1 && state.block().canProvidePower();
    }

    default boolean supportsExternalFaceHiding(BlockState state) {
        return false;
    }

    default boolean hidesNeighborFace(IBlockAccess level, BlockPos pos, BlockState state, BlockState neighbor, EnumFace face) {
        return false;
    }

    /** The side and query may be null when selecting a whole model. */
    default BlockState getAppearance(BlockState state, IBlockAccess level, BlockPos pos, EnumFace side, BlockState query, BlockPos queryPos) {
        return state;
    }

    default int getRequiredHarvestLevel(MiteRules.Harvest context, int level) { return level; }
    default java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> getLootTable() {
        return org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.defaultBlockTable((Block) this);
    }
    default boolean acceptsCraft(MiteRules.Craft context, Material required, boolean allowed) { return allowed; }
    default float getWorkbenchSpeedBonus(MiteRules.Craft context, float bonus) { return bonus; }
    default boolean acceptsSmeltingInput(ItemStack input) { return true; }
    default int getSmeltingTicks(net.minecraft.world.item.crafting.SmeltingContext context, int ticks) { return ticks; }
}

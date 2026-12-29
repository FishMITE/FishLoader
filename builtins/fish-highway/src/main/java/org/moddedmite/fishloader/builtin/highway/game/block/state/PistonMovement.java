package org.moddedmite.fishloader.builtin.highway.game.block.state;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;

/** Moving blocks retain named properties on disk. Only their display state crosses the network. */
public final class PistonMovement {
    private PistonMovement() {}
    public interface Carrier {
        void highway$carry(BlockState state, NBTTagCompound tile);
        BlockState highway$movedState();
        void highway$progress(float value);
    }

    public static BlockState renderState(Block block, IBlockAccess view, int x, int y, int z) {
        var state = Highway.getBlockState(view, x, y, z);
        if (state.block() == Block.pistonMoving && view.getBlockTileEntity(x,y,z) instanceof Carrier carrier) {
            var moved = carrier.highway$movedState();
            if (moved != null && moved.block() == block) return moved;
        }
        return state;
    }

    public static boolean movable(BlockState state, World world, BlockPos pos) {
        if (state.block() == Block.pistonMoving || !state.canMoveBlockEntity(world, pos)) return false;
        var tile = world.getBlockTileEntity(pos.getX(), pos.getY(), pos.getZ());
        return tile != null && !tile.isInvalid() && Highway.getBlockEntityType(tile.getClass())
                .filter(type -> type.isValid(state.block())).isPresent();
    }

    /** Snapshot the chain during native validation, before the first destination is overwritten. */
    public static final class Plan {
        private final java.util.Map<BlockPos, NBTTagCompound> tiles = new java.util.HashMap<>();

        public void capture(World world, BlockPos pos) {
            var tile = world.getBlockTileEntity(pos.getX(), pos.getY(), pos.getZ());
            var data = new NBTTagCompound();
            tile.writeToNBT(data);
            tiles.put(pos, (NBTTagCompound)data.copy());
        }

        public NBTTagCompound take(BlockPos pos) {
            return java.util.Objects.requireNonNull(tiles.remove(pos), "Missing piston payload at " + pos);
        }
    }

    public static void install(World world, int x, int y, int z, TileEntity moving, BlockPos source, Plan plan) {
        var state = ((WorldBlockStateAccess)world).getBlockState(source);
        var data = state.block() instanceof ITileEntityProvider && !world.isRemote ? plan.take(source) : null;
        ((Carrier)moving).highway$carry(state, data);
        world.setBlockTileEntity(x,y,z,moving);
        if (!world.isRemote) world.markBlockForUpdate(x,y,z);
    }

    public static void writeProperties(NBTTagCompound root, BlockState state) {
        var definition = StateDefinition.forBlock(state.block());
        if (definition == null || definition.getProperties().isEmpty()) return;
        var properties = new NBTTagCompound();
        for (var property : definition.getProperties())
            properties.setString(property.getName(), BlockItemState.name(state, property));
        root.setCompoundTag("MovedProperties", properties);
    }

    public static BlockState readState(NBTTagCompound root, int id, int meta) {
        var state = BlockState.of(Block.blocksList[id], meta);
        if (!root.hasKey("MovedProperties")) return state;
        var definition = StateDefinition.forBlock(state.block());
        if (definition == null || !(root.getTag("MovedProperties") instanceof NBTTagCompound properties)
                || properties.getTags().size() != definition.getProperties().size())
            throw new IllegalArgumentException("Invalid moving state for " + state.identifier());
        int index = state.getStateIndex();
        for (var property : definition.getProperties()) {
            var value = property.getValue(properties.getString(property.getName())).orElseThrow(() ->
                    new IllegalArgumentException("Bad moving property " + property.getName()));
            index = definition.withValue(property, value, index);
        }
        var result = definition.state(index);
        if (result.metadata() != meta) throw new IllegalArgumentException("Inconsistent moving block metadata");
        return result;
    }

    private record Landing(World world, BlockPos pos, BlockState state, TileEntity tile) {}
    private static final ScopedValue<Landing> LANDING = ScopedValue.newInstance();

    public static TileEntity landing(World world, int x, int y, int z) {
        if (!LANDING.isBound()) return null;
        var l = LANDING.get();
        return l.world == world && l.pos.getX() == x && l.pos.getY() == y && l.pos.getZ() == z
                && world.getBlockId(x,y,z) == l.state.block().blockID ? l.tile : null;
    }

    public static boolean finish(World world, BlockPos pos, BlockState state, NBTTagCompound saved, int flags) {
        var access = (WorldBlockStateAccess)world;
        if (saved == null) return access.setBlock(pos, state, flags);
        var tag = (NBTTagCompound)saved.copy();
        tag.setInteger("x", pos.getX());
        tag.setInteger("y", pos.getY());
        tag.setInteger("z", pos.getZ());
        var tile = TileEntity.createAndLoadEntity(tag);
        if (tile == null || !Highway.getBlockEntityType(tile.getClass()).orElseThrow().isValid(state.block()))
            throw new IllegalStateException("Invalid moving block entity for " + state.identifier());
        return ScopedValue.where(LANDING, new Landing(world, pos, state, tile))
                .call(() -> access.setBlock(pos, state, flags));
    }

    public static final int DISPLAY = 77;

    public static NBTTagCompound display(TileEntityPiston piston) {
        var state = ((Carrier)piston).highway$movedState();
        var tag = new NBTTagCompound();
        tag.setInteger("State", RuntimeStates.get().encode(state));
        tag.setInteger("Facing", piston.getPistonOrientation());
        tag.setFloat("Progress", piston.getProgress(1));
        tag.setBoolean("Extending", piston.isExtending());
        tag.setBoolean("Head", piston.shouldRenderHead());
        return tag;
    }

    public static TileEntityPiston display(int x, int y, int z, int index, int facing,
                                           float progress, boolean extending, boolean head) {
        var state = RuntimeStates.get().decode(index);
        if (state.isAir() || state.block() == Block.pistonMoving || facing < 0 || facing > 5
                || !(progress >= 0 && progress <= 1)) throw new IllegalArgumentException("Invalid piston display");
        var piston = new TileEntityPiston(state.block().blockID, state.metadata(), facing, extending, head);
        piston.xCoord = x;
        piston.yCoord = y;
        piston.zCoord = z;
        var carrier = (Carrier)piston;
        carrier.highway$carry(state, null);
        carrier.highway$progress(progress);
        return piston;
    }
}

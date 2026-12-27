package net.neoforged.neoforge.capabilities;

import java.util.*;
import net.minecraft.Block;
import net.minecraft.World;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

public final class BlockCapability<T, C> extends BaseCapability<T, C> {
    private static final CapabilityRegistry<BlockCapability<?, ?>> REGISTRY =
            new CapabilityRegistry<>(BlockCapability::new);
    final Map<Block, List<IBlockCapabilityProvider<T, C>>> providers = new IdentityHashMap<>();

    private BlockCapability(Identifier name, Class<T> type, Class<C> context) {
        super(name, type, context);
    }

    @SuppressWarnings("unchecked")
    public static <T, C> BlockCapability<T, C> create(Identifier name, Class<T> type, Class<C> context) {
        return (BlockCapability<T, C>) REGISTRY.create(name, type, context);
    }

    public static <T> BlockCapability<T, Void> createVoid(Identifier name, Class<T> type) {
        return create(name, type, Void.class);
    }

    public static <T> BlockCapability<T, Direction> createSided(Identifier name, Class<T> type) {
        return create(name, type, Direction.class);
    }

    public static List<BlockCapability<?, ?>> getAll() { return REGISTRY.getAll(); }

    private record Query(BlockCapability<?, ?> capability, World world, BlockPos pos, Object context) {}
    private static final ThreadLocal<ArrayDeque<Query>> ACTIVE = ThreadLocal.withInitial(ArrayDeque::new);

    private boolean allowed;
    private boolean denied;

    void allowProxy() { allowed = true; }
    void denyProxy() { denied = true; }
    public boolean isProxyable() { return allowed && !denied; }

    public static List<BlockCapability<?, ?>> getAllProxyable() {
        return getAll().stream().filter(BlockCapability::isProxyable).toList();
    }

    public T getCapability(World level, BlockPos pos, BlockState state, TileEntity tile, C context) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!level.isWithinBlockBounds(x, y, z) || !level.blockExists(x, y, z)) return null;
        if (state == null) state = Highway.getBlockState(level, x, y, z);
        var candidates = providers.get(state.getBlock());
        if (candidates == null) return null;
        if (tile == null) tile = level.getBlockTileEntity(x, y, z);
        var active = ACTIVE.get();
        var query = new Query(this, level, pos, context);
        if (active.size() >= 64 || active.contains(query))
            throw new IllegalStateException("Recursive capability provider " + name() + " at " + pos);
        active.push(query);
        try {
            for (var provider : candidates) {
                try {
                    T result = provider.getCapability(level, pos, state, tile, context);
                    if (result != null) return result;
                } catch (RuntimeException ex) {
                    throw providerFailure(provider, pos, ex);
                }
            }
        } finally {
            active.pop();
        }
        return null;
    }
}

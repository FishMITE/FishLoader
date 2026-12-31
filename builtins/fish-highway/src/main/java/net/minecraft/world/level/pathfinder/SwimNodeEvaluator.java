package net.minecraft.world.level.pathfinder;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.EntityLiving;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

public class SwimNodeEvaluator extends NodeEvaluator {
    private final boolean allowBreaching;
    private final Long2ObjectMap<PathType> pathTypesByPosCache = new Long2ObjectOpenHashMap<>();

    public SwimNodeEvaluator(boolean allowBreaching) {
        this.allowBreaching = allowBreaching;
    }

    @Override
    public void prepare(PathNavigationRegion level, EntityLiving entity) {
        super.prepare(level, entity);
        this.pathTypesByPosCache.clear();
    }

    @Override
    public void done() {
        super.done();
        this.pathTypesByPosCache.clear();
    }

    @Override
    public Node getStart() {
        return this.getNode(
            Mth.floor(this.mob.boundingBox.minX), Mth.floor(this.mob.boundingBox.minY + 0.5), Mth.floor(this.mob.boundingBox.minZ)
        );
    }

    @Override
    public Target getTarget(double x, double y, double z) {
        return this.getTargetNodeAt(x, y, z);
    }

    @Override
    public int getNeighbors(Node[] neighbors, Node pos) {
        int count = 0;
        Map<Direction, Node> nodes = new EnumMap<>(Direction.class);

        for (Direction direction : Direction.values()) {
            Node node = this.findAcceptedNode(pos.x + direction.getStepX(), pos.y + direction.getStepY(), pos.z + direction.getStepZ());
            nodes.put(direction, node);
            if (this.isNodeValid(node)) {
                neighbors[count++] = node;
            }
        }

        for (Direction direction : HORIZONTAL) {
            Direction secondDirection = direction.getClockWise();
            if (hasMalus(nodes.get(direction)) && hasMalus(nodes.get(secondDirection))) {
                Node diagonalNode = this.findAcceptedNode(
                    pos.x + direction.getStepX() + secondDirection.getStepX(), pos.y, pos.z + direction.getStepZ() + secondDirection.getStepZ()
                );
                if (this.isNodeValid(diagonalNode)) {
                    neighbors[count++] = diagonalNode;
                }
            }
        }

        return count;
    }

    protected boolean isNodeValid(Node node) {
        return node != null && !node.closed;
    }

    private static boolean hasMalus(Node node) {
        return node != null && node.costMalus >= 0.0F;
    }

    protected Node findAcceptedNode(int x, int y, int z) {
        Node best = null;
        PathType pathType = this.getCachedBlockType(x, y, z);
        if (this.allowBreaching && pathType == PathType.BREACH || pathType == PathType.WATER) {
            float pathCost = this.getPathfindingMalus(pathType);
            if (pathCost >= 0.0F) {
                best = this.getNode(x, y, z);
                best.type = pathType;
                best.costMalus = Math.max(best.costMalus, pathCost);
                if (this.currentContext.level().getFluidState(new BlockPos(x, y, z)).isEmpty()) {
                    best.costMalus += 8.0F;
                }
            }
        }

        return best;
    }

    protected PathType getCachedBlockType(int x, int y, int z) {
        return this.pathTypesByPosCache.computeIfAbsent(BlockPos.asLong(x, y, z), k -> this.getPathType(this.currentContext, x, y, z));
    }

    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        return this.getPathTypeOfMob(context, x, y, z, this.mob);
    }

    @Override
    public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, EntityLiving mob) {
        BlockPos pos = new BlockPos(x, y, z);

        for (int xx = x; xx < x + this.entityWidth; xx++) {
            for (int yy = y; yy < y + this.entityHeight; yy++) {
                for (int zz = z; zz < z + this.entityDepth; zz++) {
                    pos = new BlockPos(xx, yy, zz);
                    if (!context.level().contains(pos)) return PathType.BLOCKED;
                    BlockState blockState = context.getBlockState(pos);
                    FluidState fluidState = blockState.getFluidState();
                    if (fluidState.isEmpty() && context.level().isPathfindable(pos.below(), PathComputationType.WATER) && blockState.isAir()) {
                        return PathType.BREACH;
                    }

                    if (!fluidState.is(FluidTags.WATER)) {
                        return PathType.BLOCKED;
                    }
                }
            }
        }

        return context.level().isPathfindable(pos, PathComputationType.WATER) ? PathType.WATER : PathType.BLOCKED;
    }
}

package net.minecraft.world.level.pathfinder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

public class AmphibiousNodeEvaluator extends WalkNodeEvaluator {
    private final boolean prefersShallowSwimming;

    public AmphibiousNodeEvaluator(boolean prefersShallowSwimming) {
        this.prefersShallowSwimming = prefersShallowSwimming;
    }

    @Override
    protected float getPathfindingMalus(PathType type) {
        return switch (type) {
            case WATER -> 0.0F;
            case WALKABLE -> 6.0F;
            case WATER_BORDER -> 4.0F;
            default -> super.getPathfindingMalus(type);
        };
    }

    @Override
    public Node getStart() {
        return !this.mob.isInWater()
            ? super.getStart()
            : this.getStartNode(
                new BlockPos(
                    Mth.floor(this.mob.boundingBox.minX), Mth.floor(this.mob.boundingBox.minY + 0.5), Mth.floor(this.mob.boundingBox.minZ)
                )
            );
    }

    @Override
    public Target getTarget(double x, double y, double z) {
        return this.getTargetNodeAt(x, y + 0.5, z);
    }

    @Override
    public int getNeighbors(Node[] neighbors, Node pos) {
        int numValidNeighbors = super.getNeighbors(neighbors, pos);
        PathType blockPathTypeAbove = this.getCachedPathType(pos.x, pos.y + 1, pos.z);
        PathType blockPathTypeCurrent = this.getCachedPathType(pos.x, pos.y, pos.z);
        int jumpSize;
        if (this.getPathfindingMalus(blockPathTypeAbove) >= 0.0F && blockPathTypeCurrent != PathType.STICKY) {
            jumpSize = Mth.floor(Math.max(1.0F, this.mob.stepHeight));
        } else {
            jumpSize = 0;
        }

        double posHeight = this.getFloorLevel(new BlockPos(pos.x, pos.y, pos.z));
        Node upNode = this.findAcceptedNode(pos.x, pos.y + 1, pos.z, Math.max(0, jumpSize - 1), posHeight, Direction.UP, blockPathTypeCurrent);
        Node downNode = this.findAcceptedNode(pos.x, pos.y - 1, pos.z, jumpSize, posHeight, Direction.DOWN, blockPathTypeCurrent);
        if (this.isVerticalNeighborValid(upNode, pos)) {
            neighbors[numValidNeighbors++] = upNode;
        }

        if (this.isVerticalNeighborValid(downNode, pos) && blockPathTypeCurrent != PathType.DROP_DOWN) {
            neighbors[numValidNeighbors++] = downNode;
        }

        for (int i = 0; i < numValidNeighbors; i++) {
            Node neighbor = neighbors[i];
            if (neighbor.type == PathType.WATER && this.prefersShallowSwimming && neighbor.y < this.currentContext.level().getSeaLevel() - 10) {
                neighbor.costMalus++;
            }
        }

        return numValidNeighbors;
    }

    private boolean isVerticalNeighborValid(Node verticalNode, Node pos) {
        return this.isNeighborValid(verticalNode, pos) && verticalNode.type == PathType.WATER;
    }

    @Override
    protected boolean isAmphibious() {
        return true;
    }

    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        PathType blockPathType = context.getPathTypeFromState(x, y, z);
        if (blockPathType == PathType.WATER) {

            for (Direction direction : Direction.values()) {
                BlockPos reusablePos = new BlockPos(x, y, z).relative(direction);
                PathType pathType = context.getPathTypeFromState(reusablePos.getX(), reusablePos.getY(), reusablePos.getZ());
                if (pathType == PathType.BLOCKED) {
                    return PathType.WATER_BORDER;
                }
            }

            return PathType.WATER;
        } else {
            return super.getPathType(context, x, y, z);
        }
    }
}

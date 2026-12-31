package net.minecraft.world.level.pathfinder;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.AxisAlignedBB;
import net.minecraft.Block;
import net.minecraft.BlockDoor;
import net.minecraft.BlockFence;
import net.minecraft.BlockFenceGate;
import net.minecraft.BlockLeaves;
import net.minecraft.BlockRailBase;
import net.minecraft.BlockWall;
import net.minecraft.EntityLiving;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class WalkNodeEvaluator extends NodeEvaluator {
    private static final PathType[] TYPES = PathType.values();
    public static final double SPACE_BETWEEN_WALL_POSTS = 0.5;
    private static final double DEFAULT_MOB_JUMP_HEIGHT = 1.125;
    private final Long2ObjectMap<PathType> pathTypesByPosCacheByMob = new Long2ObjectOpenHashMap<>();
    private final Object2BooleanMap<AxisAlignedBB> collisionCache = new Object2BooleanOpenHashMap<>();
    private final Node[] reusableNeighbors = new Node[4];

    @Override
    public void prepare(PathNavigationRegion level, EntityLiving entity) {
        super.prepare(level, entity);
    }

    @Override
    public void done() {
        java.util.Arrays.fill(this.reusableNeighbors, null);
        this.pathTypesByPosCacheByMob.clear();
        this.collisionCache.clear();
        super.done();
    }

    @Override
    public Node getStart() {
        int startY = this.mob.getBlockPosY();
        BlockPos start = this.currentContext.mobPosition();
        if (this.canFloat() && this.mob.isInWater()) {
            while (this.currentContext.getBlockState(start.atY(startY)).getFluidState().is(FluidTags.WATER)) {
                startY++;
            }
            startY--;
        } else if (this.mob.onGround) {
            startY = Mth.floor(this.mob.posY + 0.5);
        } else {
            while (startY > this.currentContext.level().getMinY()
                    && this.currentContext.level().isPathfindable(start.atY(startY - 1), PathComputationType.LAND)) {
                startY--;
            }
        }
        start = start.atY(startY);
        if (!this.canStartAt(start)) {
            var box = this.mob.boundingBox;
            for (double x : new double[]{box.minX, box.maxX}) {
                for (double z : new double[]{box.minZ, box.maxZ}) {
                    BlockPos corner = BlockPos.containing(x, startY, z);
                    if (this.canStartAt(corner)) return this.getStartNode(corner);
                }
            }
        }
        return this.getStartNode(start);
    }

    protected Node getStartNode(BlockPos pos) {
        Node node = this.getNode(pos);
        node.type = this.getCachedPathType(node.x, node.y, node.z);
        node.costMalus = this.getPathfindingMalus(node.type);
        return node;
    }

    protected boolean canStartAt(BlockPos pos) {
        PathType blockPathType = this.getCachedPathType(pos.getX(), pos.getY(), pos.getZ());
        return blockPathType != PathType.OPEN && this.getPathfindingMalus(blockPathType) >= 0.0F;
    }

    @Override
    public Target getTarget(double x, double y, double z) {
        return this.getTargetNodeAt(x, y, z);
    }

    @Override
    public int getNeighbors(Node[] neighbors, Node pos) {
        int p = 0;
        int jumpSize = 0;
        PathType blockPathTypeAbove = this.getCachedPathType(pos.x, pos.y + 1, pos.z);
        PathType blockPathTypeCurrent = this.getCachedPathType(pos.x, pos.y, pos.z);
        if (this.getPathfindingMalus(blockPathTypeAbove) >= 0.0F && blockPathTypeCurrent != PathType.STICKY) {
            jumpSize = Mth.floor(Math.max(1.0F, this.mob.stepHeight));
        }

        double posHeight = this.getFloorLevel(new BlockPos(pos.x, pos.y, pos.z));

        for (Direction direction : HORIZONTAL) {
            Node node = this.findAcceptedNode(
                pos.x + direction.getStepX(), pos.y, pos.z + direction.getStepZ(), jumpSize, posHeight, direction, blockPathTypeCurrent
            );
            this.reusableNeighbors[direction.get2DDataValue()] = node;
            if (this.isNeighborValid(node, pos)) {
                neighbors[p++] = node;
            }
        }

        for (Direction direction : HORIZONTAL) {
            Direction secondDirection = direction.getClockWise();
            if (this.isDiagonalValid(pos, this.reusableNeighbors[direction.get2DDataValue()], this.reusableNeighbors[secondDirection.get2DDataValue()])) {
                Node diagonalNode = this.findAcceptedNode(
                    pos.x + direction.getStepX() + secondDirection.getStepX(),
                    pos.y,
                    pos.z + direction.getStepZ() + secondDirection.getStepZ(),
                    jumpSize,
                    posHeight,
                    direction,
                    blockPathTypeCurrent
                );
                if (this.isDiagonalValid(diagonalNode)) {
                    neighbors[p++] = diagonalNode;
                }
            }
        }

        return p;
    }

    protected boolean isNeighborValid(Node neighbor, Node current) {
        return neighbor != null && !neighbor.closed && (neighbor.costMalus >= 0.0F || current.costMalus < 0.0F);
    }

    protected boolean isDiagonalValid(Node pos, Node ew, Node ns) {
        if (ns == null || ew == null || ns.y > pos.y || ew.y > pos.y) {
            return false;
        }

        if (ew.type != PathType.WALKABLE_DOOR && ns.type != PathType.WALKABLE_DOOR) {
            if (!(this.mob.width > 1.0F) || !(ew.costMalus > 0.0F) && !(ns.costMalus > 0.0F)) {
                boolean canPassBetweenPosts = ns.type == PathType.FENCE && ew.type == PathType.FENCE && this.mob.width < 0.5;
                return (ns.y < pos.y || ns.costMalus >= 0.0F || canPassBetweenPosts) && (ew.y < pos.y || ew.costMalus >= 0.0F || canPassBetweenPosts);
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    protected boolean isDiagonalValid(Node diagonal) {
        if (diagonal == null || diagonal.closed) {
            return false;
        } else {
            return diagonal.type == PathType.WALKABLE_DOOR ? false : diagonal.costMalus >= 0.0F;
        }
    }

    private static boolean doesBlockHavePartialCollision(PathType type) {
        return type == PathType.FENCE || type == PathType.DOOR_WOOD_CLOSED || type == PathType.DOOR_IRON_CLOSED;
    }

    private boolean canReachWithoutCollision(Node posTo) {
        AxisAlignedBB bb = this.mob.boundingBox;
        Vec3 delta = new Vec3(
            posTo.x - this.mob.posX + (bb.maxX - bb.minX) / 2.0, posTo.y - this.mob.posY + (bb.maxY - bb.minY) / 2.0, posTo.z - this.mob.posZ + (bb.maxZ - bb.minZ) / 2.0
        );
        int steps = (int)Math.ceil(delta.length() / bb.getAverageEdgeLength());
        delta = delta.scale(1.0F / steps);

        for (int i = 1; i <= steps; i++) {
            bb = bb.translateCopy(delta.x, delta.y, delta.z);
            if (this.hasCollisions(bb)) {
                return false;
            }
        }

        return true;
    }

    protected double getFloorLevel(BlockPos pos) {
        PathNavigationRegion level = this.currentContext.level();
        return (this.canFloat() || this.isAmphibious()) && level.getFluidState(pos).is(FluidTags.WATER)
            ? pos.getY() + 0.5
            : getFloorLevel(level, pos);
    }

    public static double getFloorLevel(PathNavigationRegion level, BlockPos pos) {
        return level.floorLevel(pos.below());
    }

    protected boolean isAmphibious() {
        return false;
    }

    protected Node findAcceptedNode(int x, int y, int z, int jumpSize, double nodeHeight, Direction travelDirection, PathType blockPathTypeCurrent) {
        Node best = null;
        double maxYTarget = this.getFloorLevel(BlockPos.containing(x, y, z));
        if (maxYTarget - nodeHeight > this.getMobJumpHeight()) {
            return null;
        }

        PathType pathType = this.getCachedPathType(x, y, z);
        float pathCost = this.getPathfindingMalus(pathType);
        if (pathCost >= 0.0F) {
            best = this.getNodeAndUpdateCostToMax(x, y, z, pathType, pathCost);
        }

        if (doesBlockHavePartialCollision(blockPathTypeCurrent) && best != null && best.costMalus >= 0.0F && !this.canReachWithoutCollision(best)) {
            best = null;
        }

        if (pathType != PathType.WALKABLE && (!this.isAmphibious() || pathType != PathType.WATER)) {
            if ((best == null || best.costMalus < 0.0F)
                && jumpSize > 0
                && (pathType != PathType.FENCE || this.canWalkOverFences())
                && pathType != PathType.UNPASSABLE_RAIL
                && pathType != PathType.DROP_DOWN
                && pathType != PathType.POWDER_SNOW) {
                best = this.tryJumpOn(x, y, z, jumpSize, nodeHeight, travelDirection, blockPathTypeCurrent);
            } else if (!this.isAmphibious() && pathType == PathType.WATER && !this.canFloat()) {
                best = this.tryFindFirstNonWaterBelow(x, y, z, best);
            } else if (pathType == PathType.OPEN) {
                best = this.tryFindFirstGroundNodeBelow(x, y, z);
            } else if (doesBlockHavePartialCollision(pathType) && best == null) {
                best = this.getClosedNode(x, y, z, pathType);
            }

            return best;
        } else {
            return best;
        }
    }

    private double getMobJumpHeight() {
        return Math.max(1.125, this.mob.stepHeight);
    }

    private Node getNodeAndUpdateCostToMax(int x, int y, int z, PathType pathType, float cost) {
        Node node = this.getNode(x, y, z);
        node.type = pathType;
        node.costMalus = Math.max(node.costMalus, cost);
        return node;
    }

    private Node getBlockedNode(int x, int y, int z) {
        Node node = this.getNode(x, y, z);
        node.type = PathType.BLOCKED;
        node.costMalus = -1.0F;
        return node;
    }

    private Node getClosedNode(int x, int y, int z, PathType pathType) {
        Node node = this.getNode(x, y, z);
        node.closed = true;
        node.type = pathType;
        node.costMalus = pathType.getMalus();
        return node;
    }

    private Node tryJumpOn(
        int x, int y, int z, int jumpSize, double nodeHeight, Direction travelDirection, PathType blockPathTypeCurrent
    ) {
        Node nodeAbove = this.findAcceptedNode(x, y + 1, z, jumpSize - 1, nodeHeight, travelDirection, blockPathTypeCurrent);
        if (nodeAbove == null) {
            return null;
        }

        if (this.mob.width >= 1.0F) {
            return nodeAbove;
        }

        if (nodeAbove.type != PathType.OPEN && nodeAbove.type != PathType.WALKABLE) {
            return nodeAbove;
        }

        double centerX = x - travelDirection.getStepX() + 0.5;
        double centerZ = z - travelDirection.getStepZ() + 0.5;
        double halfWidth = this.mob.width / 2.0;
        AxisAlignedBB grow = AxisAlignedBB.getBoundingBox(
            centerX - halfWidth,
            this.getFloorLevel(BlockPos.containing(centerX, y + 1, centerZ)) + 0.001,
            centerZ - halfWidth,
            centerX + halfWidth,
            this.mob.height + this.getFloorLevel(BlockPos.containing((double)nodeAbove.x, (double)nodeAbove.y, (double)nodeAbove.z)) - 0.002,
            centerZ + halfWidth
        );
        return this.hasCollisions(grow) ? null : nodeAbove;
    }

    private Node tryFindFirstNonWaterBelow(int x, int y, int z, Node best) {
        y--;

        while (y > this.currentContext.level().getMinY()) {
            PathType pathTypeLocal = this.getCachedPathType(x, y, z);
            if (pathTypeLocal != PathType.WATER) {
                return best;
            }

            best = this.getNodeAndUpdateCostToMax(x, y, z, pathTypeLocal, this.getPathfindingMalus(pathTypeLocal));
            y--;
        }

        return best;
    }

    private Node tryFindFirstGroundNodeBelow(int x, int y, int z) {
        for (int currentY = y - 1; currentY >= this.currentContext.level().getMinY(); currentY--) {
            if (y - currentY > this.mob.getMaxSafePointTries()) {
                return this.getBlockedNode(x, currentY, z);
            }

            PathType pathType = this.getCachedPathType(x, currentY, z);
            float pathCost = this.getPathfindingMalus(pathType);
            if (pathType != PathType.OPEN) {
                if (pathCost >= 0.0F) {
                    return this.getNodeAndUpdateCostToMax(x, currentY, z, pathType, pathCost);
                }

                return this.getBlockedNode(x, currentY, z);
            }
        }

        return this.getBlockedNode(x, y, z);
    }

    private boolean hasCollisions(AxisAlignedBB aabb) {
        return this.collisionCache.computeIfAbsent(aabb, bb -> !this.currentContext.level().noCollision(this.mob, aabb));
    }

    protected PathType getCachedPathType(int x, int y, int z) {
        return this.pathTypesByPosCacheByMob.computeIfAbsent(BlockPos.asLong(x, y, z), k -> this.getPathTypeOfMob(this.currentContext, x, y, z, this.mob));
    }

    @Override
    public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, EntityLiving mob) {
        Set<PathType> blockTypes = this.getPathTypeWithinMobBB(context, x, y, z);
        if (blockTypes.size() == 1) {
            return blockTypes.iterator().next();
        }

        if (blockTypes.contains(PathType.FENCE)) {
            return PathType.FENCE;
        }

        if (blockTypes.contains(PathType.UNPASSABLE_RAIL)) {
            return PathType.UNPASSABLE_RAIL;
        }

        PathType highestMalusPathTypeWithinBB = PathType.BLOCKED;
        float highestMalusWithinBB = this.getPathfindingMalus(highestMalusPathTypeWithinBB);

        for (PathType pathType : blockTypes) {
            float malusForPathType = this.getPathfindingMalus(pathType);
            if (malusForPathType < 0.0F) {
                return pathType;
            }

            if (malusForPathType >= highestMalusWithinBB) {
                highestMalusWithinBB = malusForPathType;
                highestMalusPathTypeWithinBB = pathType;
            }
        }

        PathType currentNodePathType = this.getPathType(context, x, y, z);
        boolean isLargeMob = this.entityWidth > 1;
        if (isLargeMob) {
            boolean isCurrentNodeCheaper = this.getPathfindingMalus(currentNodePathType) < highestMalusWithinBB;
            boolean capMalusDueToCheapNode = isCurrentNodeCheaper && this.getPathfindingMalus(PathType.BIG_MOBS_CLOSE_TO_DANGER) < highestMalusWithinBB;
            return capMalusDueToCheapNode ? PathType.BIG_MOBS_CLOSE_TO_DANGER : highestMalusPathTypeWithinBB;
        } else {
            return currentNodePathType == PathType.OPEN && highestMalusPathTypeWithinBB != PathType.OPEN && highestMalusWithinBB == 0.0F
                ? PathType.OPEN
                : highestMalusPathTypeWithinBB;
        }
    }

    public Set<PathType> getPathTypeWithinMobBB(PathfindingContext context, int x, int y, int z) {
        EnumSet<PathType> blockTypes = EnumSet.noneOf(PathType.class);

        for (int dx = 0; dx < this.entityWidth; dx++) {
            for (int dy = 0; dy < this.entityHeight; dy++) {
                for (int dz = 0; dz < this.entityDepth; dz++) {
                    int xx = dx + x;
                    int yy = dy + y;
                    int zz = dz + z;
                    PathType blockType = this.getPathType(context, xx, yy, zz);
                    BlockPos mobPosition = context.mobPosition();
                    boolean canPassDoors = this.canPassDoors();
                    if (blockType == PathType.DOOR_WOOD_CLOSED && this.canOpenDoors() && canPassDoors) {
                        blockType = PathType.WALKABLE_DOOR;
                    }

                    if (blockType == PathType.DOOR_OPEN && !canPassDoors) {
                        blockType = PathType.BLOCKED;
                    }

                    if (blockType == PathType.RAIL
                        && this.getPathType(context, mobPosition.getX(), mobPosition.getY(), mobPosition.getZ()) != PathType.RAIL
                        && this.getPathType(context, mobPosition.getX(), mobPosition.getY() - 1, mobPosition.getZ()) != PathType.RAIL) {
                        blockType = PathType.UNPASSABLE_RAIL;
                    }

                    blockTypes.add(blockType);
                }
            }
        }

        return blockTypes;
    }

    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        return getPathTypeStatic(context, new BlockPos(x, y, z));
    }

    public static PathType getPathTypeStatic(EntityLiving mob, BlockPos pos) {
        return getPathTypeStatic(new PathfindingContext(new PathNavigationRegion(mob.worldObj), mob), pos);
    }

    public static PathType getPathTypeStatic(PathfindingContext context, BlockPos pos) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        PathType blockPathType = context.getPathTypeFromState(x, y, z);
        if (blockPathType == PathType.OPEN && y >= context.level().getMinY() + 1) {
            return switch (context.getPathTypeFromState(x, y - 1, z)) {
                case OPEN, WATER, LAVA, WALKABLE -> PathType.OPEN;
                case FIRE -> PathType.FIRE;
                case DAMAGING -> PathType.DAMAGING;
                case STICKY -> PathType.STICKY;
                case POWDER_SNOW -> PathType.ON_TOP_OF_POWDER_SNOW;
                case DAMAGE_CAUTIOUS -> PathType.DAMAGE_CAUTIOUS;
                case DROP_DOWN -> PathType.ON_TOP_OF_DROP_DOWN;
                default -> checkNeighbourBlocks(context, x, y, z, PathType.WALKABLE);
            };
        } else {
            return blockPathType;
        }
    }

    public static PathType checkNeighbourBlocks(PathfindingContext context, int x, int y, int z, PathType blockPathType) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        PathType pathType = context.getPathTypeFromState(x + dx, y + dy, z + dz);
                        BlockPos adjacent = new BlockPos(x + dx, y + dy, z + dz);
                        PathType override = context.getBlockState(adjacent).getAdjacentBlockPathType(
                                context.level().world(), adjacent, context.mob(), blockPathType);
                        if (override != null && override != blockPathType) return override;
                        if (pathType == PathType.DAMAGING) {
                            return PathType.DAMAGING_IN_NEIGHBOR;
                        }

                        if (pathType == PathType.FIRE || pathType == PathType.LAVA) {
                            return PathType.FIRE_IN_NEIGHBOR;
                        }

                        if (pathType == PathType.WATER) {
                            return PathType.WATER_BORDER;
                        }

                        if (pathType == PathType.DAMAGE_CAUTIOUS) {
                            return PathType.DAMAGE_CAUTIOUS;
                        }
                    }
                }
            }
        }

        return blockPathType;
    }

    protected static PathType getPathTypeFromState(PathNavigationRegion level, BlockPos pos, EntityLiving mob) {
        if (!level.contains(pos)) return PathType.BLOCKED;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return PathType.OPEN;
        PathType override = state.getBlockPathType(level.world(), pos, mob);
        if (override != null) return override;
        for (PathType type : TYPES) {
            if (type.isForState(state)) return type;
        }
        Block block = state.getBlock();
        if (block == Block.cactus) return PathType.DAMAGING;
        if (block == Block.trapdoor) return PathType.DROP_DOWN;
        if (block instanceof BlockRailBase) return PathType.RAIL;
        if (block instanceof BlockLeaves) return PathType.LEAVES;
        if (state.getFluidState().is(FluidTags.LAVA)) return PathType.LAVA;
        if (isBurningBlock(state)) return PathType.FIRE;
        if (block instanceof BlockDoor door) {
            if (door.isDoorOpen(level.world(), pos.getX(), pos.getY(), pos.getZ())) return PathType.DOOR_OPEN;
            return block == Block.doorWood ? PathType.DOOR_WOOD_CLOSED : PathType.DOOR_IRON_CLOSED;
        }
        if (block instanceof BlockFence || block instanceof BlockWall
                || block instanceof BlockFenceGate && !BlockFenceGate.isFenceGateOpen(state.metadata())) {
            return PathType.FENCE;
        }
        if (!level.isPathfindable(pos, PathComputationType.LAND)) return PathType.BLOCKED;
        return state.getFluidState().is(FluidTags.WATER) ? PathType.WATER : PathType.OPEN;
    }
}

package net.minecraft.world.entity.ai.navigation;

import com.google.common.collect.ImmutableSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.Entity;
import net.minecraft.EntityLiving;
import net.minecraft.SharedMonsterAttributes;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

public abstract class PathNavigation {
    private static final int MAX_TIME_RECOMPUTE = 20;
    private static final int STUCK_CHECK_INTERVAL = 100;
    private static final float STUCK_THRESHOLD_DISTANCE_FACTOR = 0.25F;
    protected final EntityLiving mob;
    protected final World level;
    protected final PathNavigationRegion region;
    private final java.util.EnumMap<PathType, Float> malus = new java.util.EnumMap<>(PathType.class);

    /** Opt in only for mod mobs. Return the same navigation for the lifetime of this world. */
    public interface Owner {
        PathNavigation getNavigation();

        default float getPathfindingMalus(PathType type) {
            return getNavigation().malus.getOrDefault(type, type.getMalus());
        }

        default void setPathfindingMalus(PathType type, float cost) {
            getNavigation().malus.put(type, cost);
        }

        default boolean allowBreaching() { return false; }
    }

    /** Override for a mod-specific flight or swimming controller. */
    protected void setWantedPosition(double x, double y, double z, double speed) {
        if (mob instanceof net.minecraft.world.entity.Mob modern) modern.getMoveControl().setWantedPosition(x, y, z, speed);
        else mob.getMoveHelper().setMoveTo(x, y, z, speed);
    }
    protected Path path;
    protected double speedModifier;
    protected int tick;
    protected int lastStuckCheck;
    protected Vec3 lastStuckCheckPos = Vec3.ZERO;
    protected Vec3i timeoutCachedNode = Vec3i.ZERO;
    protected long timeoutTimer;
    protected long lastTimeoutCheck;
    protected double timeoutLimit;
    protected float maxDistanceToWaypoint = 0.5F;
    protected boolean hasDelayedRecomputation;
    protected long timeLastRecompute;
    protected NodeEvaluator nodeEvaluator;
    private BlockPos targetPos;
    private int reachRange;
    private float maxVisitedNodesMultiplier = 1.0F;
    private final PathFinder pathFinder;
    private boolean isStuck;
    private long revision;

    /** A new goal can take over even when the selected path is unchanged. */
    public long revision() { return revision; }
    private float requiredPathLength = 16.0F;

    public PathNavigation(EntityLiving mob, World level) {
        this.mob = mob;
        this.level = level;
        this.region = new PathNavigationRegion(level);
        this.pathFinder = this.createPathFinder(Mth.floor(mob.getEntityAttributeBaseValue(SharedMonsterAttributes.followRange) * 16.0));
    }

    public void updatePathfinderMaxVisitedNodes() {
        int maxVisitedNodes = Mth.floor(this.getMaxPathLength() * 16.0F);
        this.pathFinder.setMaxVisitedNodes(maxVisitedNodes);
    }

    public void setRequiredPathLength(float length) {
        this.requiredPathLength = length;
        this.updatePathfinderMaxVisitedNodes();
    }

    private float getMaxPathLength() {
        return Math.max((float)this.mob.getEntityAttributeValue(SharedMonsterAttributes.followRange), this.requiredPathLength);
    }

    public void resetMaxVisitedNodesMultiplier() {
        this.maxVisitedNodesMultiplier = 1.0F;
    }

    public void setMaxVisitedNodesMultiplier(float maxVisitedNodesMultiplier) {
        this.maxVisitedNodesMultiplier = maxVisitedNodesMultiplier;
    }

    public BlockPos getTargetPos() {
        return this.targetPos;
    }

    protected abstract PathFinder createPathFinder(final int maxVisitedNodes);

    public void setSpeedModifier(double speedModifier) {
        revision++;
        this.speedModifier = speedModifier;
    }

    public void recomputePath() {
        if (this.level.getTotalWorldTime() - this.timeLastRecompute <= 20L || !this.canUpdatePath()) {
            this.hasDelayedRecomputation = true;
        } else if (this.targetPos != null) {
            this.path = null;
            this.path = this.createPath(this.targetPos, this.reachRange);
            this.timeLastRecompute = this.level.getTotalWorldTime();
            this.hasDelayedRecomputation = false;
        }
    }

    public final Path createPath(double x, double y, double z, int reachRange) {
        return this.createPath(BlockPos.containing(x, y, z), reachRange);
    }

    public Path createPath(Stream<BlockPos> positions, int reachRange) {
        return this.createPath(positions.collect(Collectors.toSet()), 8, false, reachRange);
    }

    public Path createPath(Set<BlockPos> positions, int reachRange) {
        return this.createPath(positions, 8, false, reachRange);
    }

    public Path createPath(BlockPos pos, int reachRange) {
        return this.createPath(ImmutableSet.of(pos), 8, false, reachRange);
    }

    public Path createPath(BlockPos pos, int reachRange, int maxPathLength) {
        return this.createPath(ImmutableSet.of(pos), 8, false, reachRange, maxPathLength);
    }

    public Path createPath(Entity target, int reachRange) {
        return this.createPath(ImmutableSet.of(BlockPos.containing(target.posX, target.posY, target.posZ)), 16, true, reachRange);
    }

    protected Path createPath(Set<BlockPos> targets, int radiusOffset, boolean above, int reachRange) {
        return this.createPath(targets, radiusOffset, above, reachRange, this.getMaxPathLength());
    }

    protected Path createPath(Set<BlockPos> targets, int radiusOffset, boolean above, int reachRange, float maxPathLength) {
        if (targets.isEmpty()) {
            return null;
        }

        if (this.mob.posY < this.region.getMinY()) {
            return null;
        }

        if (!this.canUpdatePath()) {
            return null;
        }

        if (this.path != null && !this.path.isDone() && targets.contains(this.targetPos)) {
            return this.path;
        }

        BlockPos fromPos = above ? BlockPos.containing(this.mob.posX, this.mob.posY, this.mob.posZ).above() : BlockPos.containing(this.mob.posX, this.mob.posY, this.mob.posZ);
        int radius = (int)(maxPathLength + radiusOffset);
        PathNavigationRegion region = new PathNavigationRegion(this.level, fromPos.offset(-radius, -radius, -radius), fromPos.offset(radius, radius, radius));
        Path path = this.pathFinder.findPath(region, this.mob, targets, maxPathLength, reachRange, this.maxVisitedNodesMultiplier);
        if (path != null && path.getTarget() != null) {
            this.targetPos = path.getTarget();
            this.reachRange = reachRange;
            this.resetTimeout();
        }

        return path;
    }

    public boolean moveTo(double x, double y, double z, double speedModifier) {
        return this.moveTo(this.createPath(x, y, z, 1), speedModifier);
    }

    public boolean moveTo(double x, double y, double z, int reachRange, double speedModifier) {
        return this.moveTo(this.createPath(x, y, z, reachRange), speedModifier);
    }

    public boolean moveTo(Entity target, double speedModifier) {
        return this.moveTo(target, 1, speedModifier);
    }

    public boolean moveTo(Entity target, int reachRange, double speedModifier) {
        Path newPath = this.createPath(target, reachRange);
        return newPath != null && this.moveTo(newPath, speedModifier);
    }

    public boolean moveTo(Path newPath, double speedModifier) {
        revision++;
        if (newPath == null) {
            this.path = null;
            return false;
        }

        boolean pathChanged = !newPath.sameAs(this.path);
        if (pathChanged) {
            this.path = newPath;
        }

        if (this.isDone()) {
            return false;
        }

        this.trimPath();
        if (this.path.getNodeCount() <= 0) {
            return false;
        }

        this.speedModifier = speedModifier;
        if (pathChanged) {
            this.resetStuckCheck();
        }

        return true;
    }

    public Path getPath() {
        return this.path;
    }

    public void tick() {
        this.tick++;
        if (this.hasDelayedRecomputation) {
            this.recomputePath();
        }

        if (!this.isDone()) {
            if (this.canUpdatePath()) {
                this.followThePath();
            } else if (this.path != null && !this.path.isDone()) {
                Vec3 mobPos = this.getTempMobPos();
                Vec3 pos = this.path.getNextEntityPos(this.mob);
                if (mobPos.y > pos.y && !this.mob.onGround && Mth.floor(mobPos.x) == Mth.floor(pos.x) && Mth.floor(mobPos.z) == Mth.floor(pos.z)) {
                    this.advancePath();
                }
            }

            if (!this.isDone()) {
                Vec3 target = this.path.getNextEntityPos(this.mob);
                this.setWantedPosition(target.x, this.getGroundY(target), target.z, this.speedModifier);
            }
        }
    }

    protected double getGroundY(Vec3 target) {
        BlockPos blockPos = BlockPos.containing(target);
        return this.region.getBlockState(blockPos.below()).isAir() ? target.y : WalkNodeEvaluator.getFloorLevel(this.region, blockPos);
    }

    protected void followThePath() {
        Vec3 mobPos = this.getTempMobPos();
        this.maxDistanceToWaypoint = this.mob.width > 0.75F ? this.mob.width / 2.0F : 0.75F - this.mob.width / 2.0F;
        Vec3i currentNodePos = this.path.getNextNodePos();
        // Neo: Fix MC-94054. The casting to int must match what is done in Path#getEntityPosAtNode
        double xDistance = Math.abs(this.mob.posX - (currentNodePos.getX() + ((int)(this.mob.width + 1)) / 2D));
        double yDistance = Math.abs(this.mob.posY - currentNodePos.getY());
        // Neo: Fix MC-94054. The casting to int must match what is done in Path#getEntityPosAtNode
        double zDistance = Math.abs(this.mob.posZ - (currentNodePos.getZ() + ((int)(this.mob.width + 1)) / 2D));
        // Neo: Fix MC-94054. Needs to be less than or equals instead of just strictly less than
        boolean isCloseEnoughToCurrentNode = xDistance <= this.maxDistanceToWaypoint
            && zDistance <= this.maxDistanceToWaypoint
            && yDistance < this.getMaxVerticalDistanceToWaypoint();
        if (isCloseEnoughToCurrentNode || this.canCutCorner(this.path.getNextNode().type) && this.shouldTargetNextNodeInDirection(mobPos)) {
            this.advancePath();
        }

        this.doStuckDetection(mobPos);
    }

    private boolean shouldTargetNextNodeInDirection(Vec3 mobPosition) {
        if (this.path.getNextNodeIndex() + 1 >= this.path.getNodeCount()) {
            return false;
        }

        Vec3 currentNode = Vec3.atBottomCenterOf(this.path.getNextNodePos());
        if (!mobPosition.closerThan(currentNode, 2.0)) {
            return false;
        }

        if (this.canMoveDirectly(mobPosition, this.path.getNextEntityPos(this.mob))) {
            return true;
        }

        Vec3 nextNode = Vec3.atBottomCenterOf(this.path.getNodePos(this.path.getNextNodeIndex() + 1));
        Vec3 mobToCurrent = currentNode.subtract(mobPosition);
        Vec3 mobToNext = nextNode.subtract(mobPosition);
        double mobToCurrentSqr = mobToCurrent.lengthSqr();
        double mobToNextSqr = mobToNext.lengthSqr();
        boolean closerToNextThanCurrent = mobToNextSqr < mobToCurrentSqr;
        boolean withinCurrentBlock = mobToCurrentSqr < 0.5;
        if (!closerToNextThanCurrent && !withinCurrentBlock) {
            return false;
        }

        Vec3 mobDirection = mobToCurrent.normalize();
        Vec3 pathDirection = mobToNext.normalize();
        return pathDirection.dot(mobDirection) < 0.0;
    }

    protected void doStuckDetection(Vec3 mobPos) {
        if (this.tick - this.lastStuckCheck > 100) {
            float effectiveSpeed = this.mob.getAIMoveSpeed() >= 1.0F ? this.mob.getAIMoveSpeed() : this.mob.getAIMoveSpeed() * this.mob.getAIMoveSpeed();
            float thresholdDistance = effectiveSpeed * 100.0F * 0.25F;
            if (mobPos.distanceToSqr(this.lastStuckCheckPos) < thresholdDistance * thresholdDistance) {
                this.isStuck = true;
                this.stop();
            } else {
                this.isStuck = false;
            }

            this.lastStuckCheck = this.tick;
            this.lastStuckCheckPos = mobPos;
        }

        if (this.path != null && !this.path.isDone()) {
            Vec3i pos = this.path.getNextNodePos();
            long time = this.level.getTotalWorldTime();
            if (pos.equals(this.timeoutCachedNode)) {
                this.timeoutTimer = this.timeoutTimer + (time - this.lastTimeoutCheck);
            } else {
                this.timeoutCachedNode = pos;
                double distToNode = mobPos.distanceTo(Vec3.atBottomCenterOf(this.timeoutCachedNode));
                this.timeoutLimit = this.mob.getAIMoveSpeed() > 0.0F ? distToNode / this.mob.getAIMoveSpeed() * 20.0 : 0.0;
            }

            if (this.timeoutLimit > 0.0 && this.timeoutTimer > this.timeoutLimit * 3.0) {
                this.timeoutPath();
            }

            this.lastTimeoutCheck = time;
        }
    }

    private void timeoutPath() {
        this.resetTimeout();
        this.stop();
    }

    private void resetTimeout() {
        this.timeoutCachedNode = Vec3i.ZERO;
        this.timeoutTimer = 0L;
        this.timeoutLimit = 0.0;
        this.isStuck = false;
    }

    private void resetStuckCheck() {
        Vec3 mobPos = this.getTempMobPos();
        this.lastStuckCheck = this.tick;
        this.lastStuckCheckPos = mobPos;
    }

    private void advancePath() {
        if (this.path != null) {
            this.path.advance();
            this.resetStuckCheck();
        }
    }

    public boolean isDone() {
        return this.path == null || this.path.isDone();
    }

    public boolean isInProgress() {
        return !this.isDone();
    }

    public void stop() {
        revision++;
        this.path = null;
    }

    protected abstract Vec3 getTempMobPos();

    protected abstract boolean canUpdatePath();

    protected void trimPath() {
        if (this.path != null) {
            for (int i = 0; i < this.path.getNodeCount(); i++) {
                Node node = this.path.getNode(i);
                Node nextNode = i + 1 < this.path.getNodeCount() ? this.path.getNode(i + 1) : null;
                BlockState state = this.region.getBlockState(new BlockPos(node.x, node.y, node.z));
                if (state.getBlock() == net.minecraft.Block.cauldron) {
                    this.path.replaceNode(i, node.cloneAndMove(node.x, node.y + 1, node.z));
                    if (nextNode != null && node.y >= nextNode.y) {
                        this.path.replaceNode(i + 1, node.cloneAndMove(nextNode.x, node.y + 1, nextNode.z));
                    }
                }
            }
        }
    }

    protected boolean canMoveDirectly(Vec3 startPos, Vec3 stopPos) {
        return false;
    }

    public boolean canCutCorner(PathType pathType) {
        return pathType != PathType.FIRE_IN_NEIGHBOR && pathType != PathType.DAMAGING_IN_NEIGHBOR && pathType != PathType.WALKABLE_DOOR;
    }

    protected static boolean isClearForMovementBetween(EntityLiving mob, Vec3 startPos, Vec3 stopPos, boolean blockedByFluids) {
        Vec3 to = new Vec3(stopPos.x, stopPos.y + mob.height * 0.5, stopPos.z);
        return mob.worldObj.getBlockCollisionForPolicies(
                net.minecraft.Vec3.createVectorHelper(startPos.x, startPos.y, startPos.z),
                net.minecraft.Vec3.createVectorHelper(to.x, to.y, to.z),
                net.minecraft.RaycastPolicies.for_physical_reach.getMutableCopy().setLiquidsPolicy(
                        blockedByFluids ? net.minecraft.RaycastPolicies.TERMINATE : net.minecraft.RaycastPolicies.IGNORE), mob) == null;
    }

    public boolean isStableDestination(BlockPos pos) {
        BlockPos below = pos.below();
        return this.region.isSolid(below);
    }

    public NodeEvaluator getNodeEvaluator() {
        return this.nodeEvaluator;
    }

    public void setCanFloat(boolean canFloat) {
        this.nodeEvaluator.setCanFloat(canFloat);
    }

    public boolean canFloat() {
        return this.nodeEvaluator.canFloat();
    }

    public boolean shouldRecomputePath(BlockPos pos) {
        if (this.hasDelayedRecomputation) {
            return false;
        } else if (this.path != null && !this.path.isDone() && this.path.getNodeCount() != 0) {
            Node target = this.path.getEndNode();
            Vec3 middlePos = new Vec3((target.x + this.mob.posX) / 2.0, (target.y + this.mob.posY) / 2.0, (target.z + this.mob.posZ) / 2.0);
            return pos.closerToCenterThan(middlePos, this.path.getNodeCount() - this.path.getNextNodeIndex());
        } else {
            return false;
        }
    }

    public float getMaxDistanceToWaypoint() {
        return this.maxDistanceToWaypoint;
    }

    public int getStuckCountdown() {
        int countdown = 100 - (this.tick - this.lastStuckCheck);
        return Math.max(countdown, 0);
    }

    public float getMaxVerticalDistanceToWaypoint() {
        return 1.0F;
    }

    public boolean isStuck() {
        return this.isStuck;
    }

    public abstract boolean canNavigateGround();

    public void setCanOpenDoors(boolean canOpenDoors) {
        this.nodeEvaluator.setCanOpenDoors(canOpenDoors);
    }
}

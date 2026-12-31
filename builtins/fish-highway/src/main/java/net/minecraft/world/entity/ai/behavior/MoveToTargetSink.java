package net.minecraft.world.entity.ai.behavior;

import com.google.common.collect.ImmutableMap;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public class MoveToTargetSink extends Behavior<Mob> {
    private static final int MAX_COOLDOWN_BEFORE_RETRYING = 40;
    private int remainingCooldown;
    private Path path;
    private BlockPos lastTargetPos;
    private float speedModifier;
    private long installed;

    public MoveToTargetSink() {
        this(150, 250);
    }

    public MoveToTargetSink(int minTimeout, int maxTimeout) {
        super(
            ImmutableMap.of(
                MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE,
                MemoryStatus.REGISTERED,
                MemoryModuleType.PATH,
                MemoryStatus.VALUE_ABSENT,
                MemoryModuleType.WALK_TARGET,
                MemoryStatus.VALUE_PRESENT
            ),
            minTimeout,
            maxTimeout
        );
    }

    protected boolean checkExtraStartConditions(WorldServer level, Mob body) {
        if (!body.getNavigation().isDone()) return false;
        if (this.remainingCooldown > 0) {
            this.remainingCooldown--;
            return false;
        }

        Brain<?> brain = Brain.of(body);
        WalkTarget walkTarget = brain.getMemory(MemoryModuleType.WALK_TARGET).get();
        boolean reachedTarget = this.reachedTarget(body, walkTarget);
        if (!reachedTarget && !isInvalidTarget(body, walkTarget) && this.tryComputePath(body, walkTarget, level.getTotalWorldTime())) {
            this.lastTargetPos = walkTarget.getTarget().currentBlockPosition();
            return true;
        }

        brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        if (reachedTarget) {
            brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        }

        return false;
    }

    protected boolean canStillUse(WorldServer level, Mob body, long timestamp) {
        if (this.path != null && this.lastTargetPos != null) {
            Optional<WalkTarget> walkTarget = Brain.of(body).getMemory(MemoryModuleType.WALK_TARGET);
            boolean invalid = walkTarget.map(target -> isInvalidTarget(body, target)).orElse(false);
            PathNavigation navigation = body.getNavigation();
            return navigation.revision() == installed && !navigation.isDone() && walkTarget.isPresent() && !this.reachedTarget(body, walkTarget.get()) && !invalid;
        } else {
            return false;
        }
    }

    protected void stop(WorldServer level, Mob body, long timestamp) {
        // A stuck or timed-out path also calls stop(). Only a live replacement owns the request.
        if (body.getNavigation().revision() != installed && body.getNavigation().isInProgress()) {
            Brain.of(body).eraseMemory(MemoryModuleType.PATH);
            this.path = null;
            return;
        }
        if (Brain.of(body).hasMemoryValue(MemoryModuleType.WALK_TARGET)
            && !this.reachedTarget(body, Brain.of(body).getMemory(MemoryModuleType.WALK_TARGET).get())
            && body.getNavigation().isStuck()) {
            this.remainingCooldown = body.getRNG().nextInt(MAX_COOLDOWN_BEFORE_RETRYING);
        }

        body.getNavigation().stop();
        Brain.of(body).eraseMemory(MemoryModuleType.WALK_TARGET);
        Brain.of(body).eraseMemory(MemoryModuleType.PATH);
        this.path = null;
    }

    protected void start(WorldServer level, Mob body, long timestamp) {
        Brain.of(body).setMemory(MemoryModuleType.PATH, this.path);
        body.getNavigation().moveTo(this.path, this.speedModifier);
        this.installed = body.getNavigation().revision();
    }

    protected void tick(WorldServer level, Mob body, long timestamp) {
        Path newPath = body.getNavigation().getPath();
        Brain<?> brain = Brain.of(body);
        if (this.path != newPath) {
            this.path = newPath;
            brain.setMemory(MemoryModuleType.PATH, Optional.ofNullable(newPath));
        }

        if (newPath != null && this.lastTargetPos != null) {
            WalkTarget walkTarget = brain.getMemory(MemoryModuleType.WALK_TARGET).get();
            if (walkTarget.getTarget().currentBlockPosition().distSqr(this.lastTargetPos) > 4.0 && this.tryComputePath(body, walkTarget, level.getTotalWorldTime())) {
                this.lastTargetPos = walkTarget.getTarget().currentBlockPosition();
                this.start(level, body, timestamp);
            }
        }
    }

    private boolean tryComputePath(Mob body, WalkTarget walkTarget, long timestamp) {
        BlockPos targetPos = walkTarget.getTarget().currentBlockPosition();
        this.path = body.getNavigation().createPath(targetPos, walkTarget.getCloseEnoughDist());
        this.speedModifier = walkTarget.getSpeedModifier();
        Brain<?> brain = Brain.of(body);
        if (this.reachedTarget(body, walkTarget)) {
            brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        } else {
            boolean canReach = this.path != null && this.path.canReach();
            if (canReach) {
                brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
            } else if (!brain.hasMemoryValue(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE)) {
                brain.setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, timestamp);
            }

            if (this.path != null) {
                return true;
            }

            if (!(body instanceof PathfinderMob pathfinder)) return false;
            Vec3 partialStep = DefaultRandomPos.getPosTowards(pathfinder, 10, 7, Vec3.atBottomCenterOf(targetPos), (float) (Math.PI / 2));
            if (partialStep != null) {
                this.path = body.getNavigation().createPath(partialStep.x, partialStep.y, partialStep.z, 0);
                return this.path != null;
            }
        }

        return false;
    }

    private boolean reachedTarget(Mob body, WalkTarget walkTarget) {
        return walkTarget.getTarget().currentBlockPosition().distManhattan(body.blockPosition()) <= walkTarget.getCloseEnoughDist();
    }

    private static boolean isInvalidTarget(Mob body, WalkTarget walkTarget) {
        return walkTarget.getTarget() instanceof EntityTracker tracker
                && (tracker.getEntity().worldObj != body.worldObj || !tracker.getEntity().isEntityAlive());
    }
}

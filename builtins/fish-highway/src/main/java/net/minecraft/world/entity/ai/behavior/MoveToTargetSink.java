package net.minecraft.world.entity.ai.behavior;

import java.util.Map;
import net.minecraft.EntityLiving;
import net.minecraft.PathEntity;
import net.minecraft.WorldServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;
import static net.minecraft.world.entity.ai.memory.MemoryStatus.*;

/** Owns only the path installed by this behavior. A different goal may replace it. */
public class MoveToTargetSink extends Behavior<EntityLiving> {
    private PathEntity path;
    private WalkTarget walk;
    private BlockPos destination;
    private int retry;

    public MoveToTargetSink() { this(150, 250); }
    public MoveToTargetSink(int min, int max) {
        super(Map.of(WALK_TARGET, VALUE_PRESENT, PATH, VALUE_ABSENT, CANT_REACH_WALK_TARGET_SINCE, REGISTERED), min, max);
    }

    private boolean finished(EntityLiving mob) {
        if (walk.getTarget() instanceof EntityTracker tracker) {
            var target = tracker.getEntity();
            if (target.worldObj != mob.worldObj || !target.isEntityAlive()) return true;
        }
        var p = walk.getTarget().currentBlockPosition();
        return Math.abs(Math.floor(mob.posX) - p.getX()) + Math.abs(Math.floor(mob.posY) - p.getY())
                + Math.abs(Math.floor(mob.posZ) - p.getZ()) <= walk.getCloseEnoughDist();
    }

    private boolean route(EntityLiving mob, long now) {
        var brain = Brain.of(mob);
        var nav = mob.getNavigator();
        destination = walk.getTarget().currentBlockPosition();
        var pos = walk.getTarget().currentPosition();
        if (mob.worldObj.blockExists(destination.getX(), destination.getY(), destination.getZ())
                && nav.tryMoveToXYZ(pos.xCoord, pos.yCoord, pos.zCoord, walk.getSpeedModifier())) {
            path = nav.getPath();
            brain.setMemory(PATH, path);
            return true;
        }
        failed(brain, now);
        return false;
    }

    private void failed(Brain<?> brain, long now) {
        if (!brain.hasMemoryValue(CANT_REACH_WALK_TARGET_SINCE)) brain.setMemory(CANT_REACH_WALK_TARGET_SINCE, now);
        retry = 20;
        brain.eraseMemory(WALK_TARGET);
    }

    protected boolean checkExtraStartConditions(WorldServer world, EntityLiving mob) {
        // Knockback temporarily disables land navigation. Keep the intent until landing.
        if (!mob.onGround && !mob.isInWater()) return false;
        var brain = Brain.of(mob);
        walk = brain.getMemory(WALK_TARGET).orElseThrow();
        if (retry > 0 && destination.equals(walk.getTarget().currentBlockPosition())) {
            retry--;
            walk = null;
            return false;
        }
        retry = 0;
        if (finished(mob)) {
            brain.eraseMemory(WALK_TARGET);
            brain.eraseMemory(CANT_REACH_WALK_TARGET_SINCE);
        } else if (route(mob, world.getTotalWorldTime())) return true;
        walk = null;
        return false;
    }

    protected boolean canStillUse(WorldServer level, EntityLiving mob, long now) {
        var brain = Brain.of(mob);
        if (!brain.isMemoryValue(WALK_TARGET, walk)) return false;
        if (finished(mob)) {
            brain.eraseMemory(CANT_REACH_WALK_TARGET_SINCE);
            return false;
        }
        var nav = mob.getNavigator();
        if (nav.getPath() != null && nav.getPath() != path) return false;
        var p = walk.getTarget().currentBlockPosition();
        int moved = Math.abs(p.getX() - destination.getX()) + Math.abs(p.getY() - destination.getY())
                + Math.abs(p.getZ() - destination.getZ());
        if (moved > 2 || (moved > 0 && nav.noPath())) return route(mob, now);
        if (!nav.noPath()) return true;
        failed(brain, now);
        return false;
    }

    protected void stop(WorldServer level, EntityLiving mob, long now) {
        var brain = Brain.of(mob);
        if (mob.getNavigator().getPath() == path) mob.getNavigator().clearPathEntity();
        if (brain.isMemoryValue(PATH, path)) brain.eraseMemory(PATH);
        if (brain.isMemoryValue(WALK_TARGET, walk)) brain.eraseMemory(WALK_TARGET);
        path = null;
        walk = null;
    }
}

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
import static org.moddedmite.fishloader.builtin.highway.game.entity.ai.NavigationBridge.revision;

/** Owns only the path installed by this behavior. A different goal may replace it. */
public class MoveToTargetSink extends Behavior<EntityLiving> {
    private PathEntity path;
    private WalkTarget walk;
    private BlockPos destination;
    private int retry;
    private long installed;
    private boolean yielded;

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
        long before = revision(nav);
        if (mob.worldObj.blockExists(destination.getX(), destination.getY(), destination.getZ())) {
            var candidate = nav.getPathToXYZ(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5);
            if (revision(nav) != before || !brain.isMemoryValue(WALK_TARGET, walk)) {
                yielded = true;
                return false;
            }
            if (candidate != null && candidate.getCurrentPathLength() > 0 && !candidate.isFinished()
                    && nav.setPath(candidate, walk.getSpeedModifier())) {
                if (revision(nav) != before + 1) {
                    yielded = true;
                    return false;
                }
                installed = revision(nav);
                path = nav.getPath();
                brain.setMemory(PATH, path);
                var end = path.getFinalPathPoint();
                if (end != null && Math.abs(end.xCoord - destination.getX()) + Math.abs(end.yCoord - destination.getY())
                        + Math.abs(end.zCoord - destination.getZ()) <= walk.getCloseEnoughDist())
                    brain.eraseMemory(CANT_REACH_WALK_TARGET_SINCE);
                else if (!brain.hasMemoryValue(CANT_REACH_WALK_TARGET_SINCE))
                    brain.setMemory(CANT_REACH_WALK_TARGET_SINCE, now);
                return true;
            }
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
        if (!mob.getNavigator().noPath()) return false;
        yielded = false;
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
        if (revision(mob.getNavigator()) != installed) {
            yielded = true;
            return false;
        }
        var request = brain.getMemory(WALK_TARGET).orElse(null);
        if (request != walk) {
            if (request == null || !(request.getTarget() instanceof EntityTracker next)
                    || !(walk.getTarget() instanceof EntityTracker old) || next.getEntity() != old.getEntity()
                    || mob.getNavigator().getPath() != path) return false;
            mob.getNavigator().setSpeed(request.getSpeedModifier());
            installed = revision(mob.getNavigator());
            walk = request;
        }
        if (finished(mob)) {
            brain.eraseMemory(CANT_REACH_WALK_TARGET_SINCE);
            return false;
        }
        var nav = mob.getNavigator();
        if (nav.getPath() != null && nav.getPath() != path) {
            yielded = true;
            return false;
        }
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
        if (revision(mob.getNavigator()) == installed && mob.getNavigator().getPath() == path) mob.getNavigator().clearPathEntity();
        if (brain.isMemoryValue(PATH, path)) brain.eraseMemory(PATH);
        if (!yielded && brain.isMemoryValue(WALK_TARGET, walk)) brain.eraseMemory(WALK_TARGET);
        path = null;
        walk = null;
    }
}

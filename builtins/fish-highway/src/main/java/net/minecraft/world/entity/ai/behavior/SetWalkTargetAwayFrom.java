package net.minecraft.world.entity.ai.behavior;

import java.util.function.Function;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.*;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET;

public final class SetWalkTargetAwayFrom {
    public static OneShot<EntityCreature> entity(MemoryModuleType<? extends Entity> key, float speed, int distance, boolean interrupt) {
        return create(key, speed, distance, interrupt, e -> Vec3.createVectorHelper(e.posX, e.posY, e.posZ));
    }
    public static OneShot<EntityCreature> pos(MemoryModuleType<BlockPos> key, float speed, int distance, boolean interrupt) {
        return create(key, speed, distance, interrupt, p -> new BlockPosTracker(p).currentPosition());
    }
    private static <T> OneShot<EntityCreature> create(MemoryModuleType<T> key, float speed, int distance,
                                                       boolean interrupt, Function<T, Vec3> position) {
        return BehaviorBuilder.create(i -> i.group(i.registered(WALK_TARGET), i.present(key)).apply(i,
                (walk, danger) -> (world, mob, time) -> {
                    var from = position.apply(i.get(danger));
                    double current = mob.getDistanceSq(from.xCoord, from.yCoord, from.zCoord);
                    if (current >= (double)distance * distance) return false;
                    var old = i.tryGet(walk).orElse(null);
                    if (old != null) {
                        var goal = old.getTarget().currentPosition();
                        if (!interrupt || (old.getSpeedModifier() == speed && (goal.xCoord - mob.posX) * (from.xCoord - mob.posX)
                                + (goal.yCoord - mob.posY) * (from.yCoord - mob.posY)
                                + (goal.zCoord - mob.posZ) * (from.zCoord - mob.posZ) < 0)) return false;
                    }
                    for (int n = 0; n < 5; n++) {
                        var next = RandomPositionGenerator.findRandomTargetBlockAwayFrom(mob, 16, 7, from);
                        if (next != null && next.squareDistanceTo(from) > current) {
                            walk.set(new WalkTarget(next, speed, 0));
                            return true;
                        }
                    }
                    return false;
                }));
    }
}

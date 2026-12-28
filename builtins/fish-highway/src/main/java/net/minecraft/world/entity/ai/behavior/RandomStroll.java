package net.minecraft.world.entity.ai.behavior;

import net.minecraft.EntityCreature;
import net.minecraft.RandomPositionGenerator;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET;

public final class RandomStroll {
    public static OneShot<EntityCreature> stroll(float speed) { return stroll(speed, true); }
    public static OneShot<EntityCreature> stroll(float speed, boolean water) { return stroll(speed, 10, 7, water); }
    public static OneShot<EntityCreature> stroll(float speed, int horizontal, int vertical) {
        return stroll(speed, horizontal, vertical, true);
    }
    private static OneShot<EntityCreature> stroll(float speed, int horizontal, int vertical, boolean water) {
        return BehaviorBuilder.create(i -> i.group(i.absent(WALK_TARGET)).apply(i, walk -> (level, mob, time) -> {
            if (!water && mob.isInWater()) return false;
            var pos = RandomPositionGenerator.findRandomTarget(mob, horizontal, vertical);
            if (pos == null) return false;
            walk.set(new WalkTarget(pos, speed, 0));
            return true;
        }));
    }
}

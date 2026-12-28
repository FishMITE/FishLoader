package net.minecraft.world.entity.ai.behavior;

import net.minecraft.EntityLivingBase;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;

public final class BabyFollowAdult {
    public static OneShot<EntityLivingBase> create(int min, int max, float speed) {
        return create(min, max, body -> speed, NEAREST_VISIBLE_ADULT, false);
    }

    public static OneShot<EntityLivingBase> create(int min, int max,
            java.util.function.Function<EntityLivingBase, Float> speed,
            net.minecraft.world.entity.ai.memory.MemoryModuleType<? extends EntityLivingBase> nearest,
            boolean targetEye) {
        if (min < 1 || max < min) throw new IllegalArgumentException("Invalid follow range");
        return BehaviorBuilder.create(i -> i.group(i.present(nearest), i.registered(LOOK_TARGET),
                i.absent(WALK_TARGET)).apply(i, (adult, look, walk) -> (world, body, time) -> {
            var target = i.get(adult);
            if (!body.isChild() || target.worldObj != world || !target.isEntityAlive() || target.isChild()) return false;
            double distance = body.getDistanceSqToEntity(target);
            if (distance < (double)min * min || distance >= (max + 1.0) * (max + 1.0)) return false;
            look.set(new EntityTracker(target, true, targetEye));
            walk.set(new WalkTarget(new EntityTracker(target, targetEye, targetEye), speed.apply(body), min - 1));
            return true;
        }));
    }
}

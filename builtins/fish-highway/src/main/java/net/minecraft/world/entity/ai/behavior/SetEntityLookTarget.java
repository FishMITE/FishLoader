package net.minecraft.world.entity.ai.behavior;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;

public class SetEntityLookTarget {
    public static OneShot<EntityLivingBase> create(float maxDist) {
        return create(mob -> true, maxDist);
    }

    public static OneShot<EntityLivingBase> create(Predicate<EntityLivingBase> predicate, float maxDist) {
        float maxDistSqr = maxDist * maxDist;
        return BehaviorBuilder.create(
            i -> i.group(i.absent(MemoryModuleType.LOOK_TARGET), i.present(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES))
                .apply(
                    i,
                    (lookTarget, nearestEntities) -> (level, body, timestamp) -> {
                        Optional<EntityLivingBase> target = i.<NearestVisibleLivingEntities>get(nearestEntities)
                            .findClosest(predicate.and(mob -> mob.getDistanceSqToEntity(body) <= maxDistSqr && body.riddenByEntity != mob));
                        if (target.isEmpty()) {
                            return false;
                        }

                        lookTarget.set(new EntityTracker(target.get(), true));
                        return true;
                    }
                )
        );
    }
}

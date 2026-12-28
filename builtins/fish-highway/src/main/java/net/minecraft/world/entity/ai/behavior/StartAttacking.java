package net.minecraft.world.entity.ai.behavior;

import java.util.Optional;
import net.minecraft.WorldServer;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityLiving;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class StartAttacking {
    public static <E extends EntityLiving> BehaviorControl<E> create(StartAttacking.TargetFinder<E> targetFinderFunction) {
        return create((level, body) -> true, targetFinderFunction);
    }

    public static <E extends EntityLiving> BehaviorControl<E> create(
        StartAttacking.StartAttackingCondition<E> canAttackPredicate, StartAttacking.TargetFinder<E> targetFinderFunction
    ) {
        return BehaviorBuilder.create(
            i -> i.group(i.absent(MemoryModuleType.ATTACK_TARGET), i.registered(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE))
                .apply(i, (attackTarget, cantReachSince) -> (level, body, timestamp) -> {
                    if (!canAttackPredicate.test(level, body)) {
                        return false;
                    }

                    Optional<? extends EntityLivingBase> target = targetFinderFunction.get(level, body);
                    if (target.isEmpty()) {
                        return false;
                    }

                    EntityLivingBase targetEntity = target.get();
                    if (!Sensor.isEntityAttackableIgnoringLineOfSight(level, body, targetEntity)) {
                        return false;
                    }

                    attackTarget.set(targetEntity);
                    cantReachSince.erase();
                    return true;
                })
        );
    }

    @FunctionalInterface
    public interface StartAttackingCondition<E> {
        boolean test(WorldServer level, E body);
    }

    @FunctionalInterface
    public interface TargetFinder<E> {
        Optional<? extends EntityLivingBase> get(WorldServer level, E body);
    }
}

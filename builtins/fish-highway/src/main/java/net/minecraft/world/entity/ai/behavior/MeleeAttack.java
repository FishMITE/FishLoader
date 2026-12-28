package net.minecraft.world.entity.ai.behavior;

import java.util.function.Predicate;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityLiving;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.CombatBridge;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;

public class MeleeAttack {
    public static <T extends EntityLiving> OneShot<T> create(int cooldownBetweenAttacks) {
        return create(body -> true, cooldownBetweenAttacks);
    }

    public static <T extends EntityLiving> OneShot<T> create(Predicate<T> canAttackPredicate, int cooldownBetweenAttacks) {
        return BehaviorBuilder.create(
            i -> i.group(
                    i.registered(MemoryModuleType.LOOK_TARGET),
                    i.present(MemoryModuleType.ATTACK_TARGET),
                    i.absent(MemoryModuleType.ATTACK_COOLING_DOWN),
                    i.present(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES)
                )
                .apply(
                    i,
                    (lookTarget, attackTarget, attackCoolingDown, nearestEntities) -> (level, body, timestamp) -> {
                        EntityLivingBase target = i.get(attackTarget);
                        if (canAttackPredicate.test(body) && !CombatBridge.ranged(body)
                            && Sensor.isEntityAttackableIgnoringLineOfSight(level, body, target)
                            && body.hasLineOfStrikeAndTargetIsWithinStrikingDistance(target)
                            && i.<NearestVisibleLivingEntities>get(nearestEntities).contains(target)) {
                            lookTarget.set(new EntityTracker(target, true));
                            body.swingArm();
                            body.attackEntityAsMob(target);
                            attackCoolingDown.setWithExpiry(true, cooldownBetweenAttacks);
                            return true;
                        } else {
                            return false;
                        }
                    }
                )
        );
    }

}

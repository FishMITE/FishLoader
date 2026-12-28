package net.minecraft.world.entity.ai.behavior;

import java.util.Optional;
import java.util.function.Function;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityLiving;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.CombatBridge;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;
import net.minecraft.world.entity.ai.memory.WalkTarget;

public class SetWalkTargetFromAttackTargetIfTargetOutOfReach {

    public static BehaviorControl<EntityLiving> create(float speedModifier) {
        return create(mob -> speedModifier);
    }

    public static BehaviorControl<EntityLiving> create(Function<EntityLivingBase, Float> speedModifier) {
        return BehaviorBuilder.create(
            i -> i.group(
                    i.registered(MemoryModuleType.WALK_TARGET),
                    i.registered(MemoryModuleType.LOOK_TARGET),
                    i.present(MemoryModuleType.ATTACK_TARGET),
                    i.registered(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES)
                )
                .apply(i, (walkTarget, lookTarget, attackTarget, nearestEntities) -> (level, body, timestamp) -> {
                    EntityLivingBase toAttack = i.get(attackTarget);
                    Optional<NearestVisibleLivingEntities> entities = i.tryGet(nearestEntities);
                    if (entities.isPresent() && entities.get().contains(toAttack) && CombatBridge.withinRange(body, toAttack)) {
                        walkTarget.erase();
                    } else {
                        if (!(i.tryGet(lookTarget).orElse(null) instanceof EntityTracker gaze) || gaze.getEntity() != toAttack)
                            lookTarget.set(new EntityTracker(toAttack, true));
                        float speed = speedModifier.apply(body);
                        var current = i.tryGet(walkTarget).orElse(null);
                        if (current != null && current.getSpeedModifier() == speed && current.getTarget() instanceof EntityTracker tracker && tracker.getEntity() == toAttack)
                            return true;
                        walkTarget.set(new WalkTarget(new EntityTracker(toAttack, false), speed, 0));
                    }

                    return true;
                })
        );
    }
}

package net.minecraft.world.entity.ai.behavior;

import java.util.Optional;
import net.minecraft.WorldServer;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityLiving;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class StopAttackingIfTargetInvalid {
    private static final int TIMEOUT_TO_GET_WITHIN_ATTACK_RANGE = 200;

    public static <E extends EntityLiving> BehaviorControl<E> create(StopAttackingIfTargetInvalid.TargetErasedCallback<E> onTargetErased) {
        return create((level, entity) -> false, onTargetErased, true);
    }

    public static <E extends EntityLiving> BehaviorControl<E> create(StopAttackingIfTargetInvalid.StopAttackCondition stopAttackingWhen) {
        return create(stopAttackingWhen, (level, body, target) -> {}, true);
    }

    public static <E extends EntityLiving> BehaviorControl<E> create() {
        return create((level, entity) -> false, (level, body, target) -> {}, true);
    }

    public static <E extends EntityLiving> BehaviorControl<E> create(
        StopAttackingIfTargetInvalid.StopAttackCondition stopAttackingWhen,
        StopAttackingIfTargetInvalid.TargetErasedCallback<E> onTargetErased,
        boolean canGrowTiredOfTryingToReachTarget
    ) {
        return BehaviorBuilder.create(
            i -> i.group(i.present(MemoryModuleType.ATTACK_TARGET), i.registered(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE),
                    i.registered(MemoryModuleType.WALK_TARGET), i.registered(MemoryModuleType.LOOK_TARGET))
                .apply(
                    i,
                    (attackTarget, cantReachSince, walk, look) -> (level, body, timestamp) -> {
                        EntityLivingBase target = i.get(attackTarget);
                        if (Sensor.isEntityAttackableIgnoringLineOfSight(level, body, target)
                            && (!canGrowTiredOfTryingToReachTarget || !isTiredOfTryingToReachTarget(body, i.tryGet(cantReachSince)))
                            && !stopAttackingWhen.test(level, target)) {
                            return true;
                        }

                        onTargetErased.accept(level, body, target);
                        if (i.tryGet(walk).map(w -> w.getTarget() instanceof EntityTracker tracker
                                && tracker.getEntity() == target).orElse(false)) walk.erase();
                        if (i.tryGet(look).orElse(null) instanceof EntityTracker tracker && tracker.getEntity() == target)
                            look.erase();
                        attackTarget.erase();
                        return true;
                    }
                )
        );
    }

    private static boolean isTiredOfTryingToReachTarget(EntityLivingBase body, Optional<Long> cantReachSince) {
        return cantReachSince.isPresent() && body.worldObj.getTotalWorldTime() - cantReachSince.get() > TIMEOUT_TO_GET_WITHIN_ATTACK_RANGE;
    }

    @FunctionalInterface
    public interface StopAttackCondition {
        boolean test(WorldServer level, EntityLivingBase target);
    }

    @FunctionalInterface
    public interface TargetErasedCallback<E> {
        void accept(WorldServer level, E body, EntityLivingBase target);
    }
}

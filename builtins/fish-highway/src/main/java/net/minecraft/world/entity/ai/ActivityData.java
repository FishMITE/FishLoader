package net.minecraft.world.entity.ai;

import com.google.common.collect.ImmutableList.Builder;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.schedule.Activity;

public record ActivityData<E extends EntityLivingBase>(
    Activity activityType,
    ImmutableList<? extends Pair<Integer, ? extends BehaviorControl<? super E>>> behaviorPriorityPairs,
    Set<Pair<MemoryModuleType<?>, MemoryStatus>> conditions,
    Set<MemoryModuleType<?>> memoriesToEraseWhenStopped
) {
    public static <E extends EntityLivingBase> ActivityData<E> create(
        Activity activity, int priorityOfFirstBehavior, ImmutableList<? extends BehaviorControl<? super E>> behaviorList
    ) {
        return create(activity, createPriorityPairs(priorityOfFirstBehavior, behaviorList));
    }

    public static <E extends EntityLivingBase> ActivityData<E> create(
        Activity activity,
        int priorityOfFirstBehavior,
        ImmutableList<? extends BehaviorControl<? super E>> behaviorList,
        MemoryModuleType<?> memoryThatMustHaveValueAndWillBeErasedAfter
    ) {
        Set<Pair<MemoryModuleType<?>, MemoryStatus>> conditions = ImmutableSet.of(
            Pair.of(memoryThatMustHaveValueAndWillBeErasedAfter, MemoryStatus.VALUE_PRESENT)
        );
        Set<MemoryModuleType<?>> memoriesToEraseWhenStopped = ImmutableSet.of(memoryThatMustHaveValueAndWillBeErasedAfter);
        return create(activity, createPriorityPairs(priorityOfFirstBehavior, behaviorList), conditions, memoriesToEraseWhenStopped);
    }

    public static <E extends EntityLivingBase> ActivityData<E> create(
        Activity activity, ImmutableList<? extends Pair<Integer, ? extends BehaviorControl<? super E>>> behaviorPriorityPairs
    ) {
        return create(activity, behaviorPriorityPairs, ImmutableSet.of(), new HashSet<>());
    }

    public static <E extends EntityLivingBase> ActivityData<E> create(
        Activity activity,
        int priorityOfFirstBehavior,
        ImmutableList<? extends BehaviorControl<? super E>> behaviorList,
        Set<Pair<MemoryModuleType<?>, MemoryStatus>> conditions
    ) {
        return create(activity, createPriorityPairs(priorityOfFirstBehavior, behaviorList), conditions);
    }

    public static <E extends EntityLivingBase> ActivityData<E> create(
        Activity activity,
        ImmutableList<? extends Pair<Integer, ? extends BehaviorControl<? super E>>> behaviorPriorityPairs,
        Set<Pair<MemoryModuleType<?>, MemoryStatus>> conditions
    ) {
        return create(activity, behaviorPriorityPairs, conditions, new HashSet<>());
    }

    public static <E extends EntityLivingBase> ActivityData<E> create(
        Activity activity,
        ImmutableList<? extends Pair<Integer, ? extends BehaviorControl<? super E>>> behaviorPriorityPairs,
        Set<Pair<MemoryModuleType<?>, MemoryStatus>> conditions,
        Set<MemoryModuleType<?>> memoriesToEraseWhenStopped
    ) {
        return new ActivityData<>(activity, behaviorPriorityPairs, conditions, memoriesToEraseWhenStopped);
    }

    public static <E extends EntityLivingBase> ImmutableList<? extends Pair<Integer, ? extends BehaviorControl<? super E>>> createPriorityPairs(
        int priorityOfFirstBehavior, ImmutableList<? extends BehaviorControl<? super E>> behaviorList
    ) {
        int nextPrio = priorityOfFirstBehavior;
        Builder<Pair<Integer, ? extends BehaviorControl<? super E>>> listBuilder = ImmutableList.builder();

        for (BehaviorControl<? super E> behavior : behaviorList) {
            listBuilder.add(Pair.of(nextPrio++, behavior));
        }

        return listBuilder.build();
    }
}

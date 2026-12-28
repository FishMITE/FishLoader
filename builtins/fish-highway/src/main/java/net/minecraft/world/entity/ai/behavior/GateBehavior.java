package net.minecraft.world.entity.ai.behavior;

import com.mojang.datafixers.util.Pair;
import java.util.HashSet;
import java.util.List;
import java.util.Map.Entry;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

public class GateBehavior<E extends EntityLivingBase> implements BehaviorControl<E> {
    private final Map<MemoryModuleType<?>, MemoryStatus> entryCondition;
    private final Set<MemoryModuleType<?>> exitErasedMemories;
    private final GateBehavior.OrderPolicy orderPolicy;
    private final GateBehavior.RunningPolicy runningPolicy;
    private final ShufflingList<BehaviorControl<? super E>> behaviors = new ShufflingList<>();
    private Behavior.Status status = Behavior.Status.STOPPED;

    public GateBehavior(
        Map<MemoryModuleType<?>, MemoryStatus> entryCondition,
        Set<MemoryModuleType<?>> exitErasedMemories,
        GateBehavior.OrderPolicy orderPolicy,
        GateBehavior.RunningPolicy runningPolicy,
        List<Pair<? extends BehaviorControl<? super E>, Integer>> behaviors
    ) {
        this.entryCondition = Map.copyOf(entryCondition);
        this.exitErasedMemories = Set.copyOf(exitErasedMemories);
        this.orderPolicy = orderPolicy;
        this.runningPolicy = runningPolicy;
        behaviors.forEach(entry -> this.behaviors.add(entry.getFirst(), entry.getSecond()));
    }

    @Override
    public Behavior.Status getStatus() {
        return this.status;
    }

    @Override
    public Set<MemoryModuleType<?>> getRequiredMemories() {
        Set<MemoryModuleType<?>> memories = new HashSet<>(this.entryCondition.keySet());
        memories.addAll(exitErasedMemories);

        for (BehaviorControl<? super E> behavior : this.behaviors) {
            memories.addAll(behavior.getRequiredMemories());
        }

        return memories;
    }

    private boolean hasRequiredMemories(E body) {
        for (Entry<MemoryModuleType<?>, MemoryStatus> entry : this.entryCondition.entrySet()) {
            MemoryModuleType<?> memoryType = entry.getKey();
            MemoryStatus requiredStatus = entry.getValue();
            if (!Brain.of(body).checkMemory(memoryType, requiredStatus)) {
                return false;
            }
        }

        return true;
    }

    @Override
    public final boolean tryStart(WorldServer level, E body, long timestamp) {
        if (this.hasRequiredMemories(body)) {
            this.status = Behavior.Status.RUNNING;
            this.orderPolicy.apply(this.behaviors);
            this.runningPolicy.apply(this.behaviors.stream(), level, body, timestamp);
            return true;
        } else {
            return false;
        }
    }

    @Override
    public final void tickOrStop(WorldServer level, E body, long timestamp) {
        this.behaviors.stream().filter(goal -> goal.getStatus() == Behavior.Status.RUNNING).forEach(goal -> goal.tickOrStop(level, body, timestamp));
        if (this.behaviors.stream().noneMatch(g -> g.getStatus() == Behavior.Status.RUNNING)) {
            this.doStop(level, body, timestamp);
        }
    }

    @Override
    public final void doStop(WorldServer level, E body, long timestamp) {
        this.status = Behavior.Status.STOPPED;
        this.behaviors.stream().filter(goal -> goal.getStatus() == Behavior.Status.RUNNING).forEach(goal -> goal.doStop(level, body, timestamp));
        if (!this.exitErasedMemories.isEmpty()) this.exitErasedMemories.forEach(Brain.of(body)::eraseMemory);
    }

    @Override
    public String debugString() {
        Set<String> runningBehaviours = this.behaviors
            .stream()
            .filter(goal -> goal.getStatus() == Behavior.Status.RUNNING)
            .map(b -> b.getClass().getSimpleName())
            .collect(Collectors.toSet());
        return this.getClass().getSimpleName() + ": " + runningBehaviours;
    }

    public enum OrderPolicy {
        ORDERED(t -> {}),
        SHUFFLED(ShufflingList::shuffle);

        private final Consumer<ShufflingList<?>> consumer;

        OrderPolicy(Consumer<ShufflingList<?>> consumer) {
            this.consumer = consumer;
        }

        public void apply(ShufflingList<?> list) {
            this.consumer.accept(list);
        }
    }

    public enum RunningPolicy {
        RUN_ONE {
            @Override
            public <E extends EntityLivingBase> void apply(Stream<BehaviorControl<? super E>> behaviors, WorldServer level, E body, long timestamp) {
                behaviors.filter(goal -> goal.getStatus() == Behavior.Status.STOPPED).filter(goal -> goal.tryStart(level, body, timestamp)).findFirst();
            }
        },
        TRY_ALL {
            @Override
            public <E extends EntityLivingBase> void apply(Stream<BehaviorControl<? super E>> behaviors, WorldServer level, E body, long timestamp) {
                behaviors.filter(goal -> goal.getStatus() == Behavior.Status.STOPPED).forEach(goal -> goal.tryStart(level, body, timestamp));
            }
        };

        public abstract <E extends EntityLivingBase> void apply(
            final Stream<BehaviorControl<? super E>> behaviors, final WorldServer level, final E body, final long timestamp
        );
    }
}

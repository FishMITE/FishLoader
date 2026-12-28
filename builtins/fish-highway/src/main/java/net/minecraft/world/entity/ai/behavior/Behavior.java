package net.minecraft.world.entity.ai.behavior;

import java.util.Map.Entry;
import java.util.Map;
import java.util.Set;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

public abstract class Behavior<E extends EntityLivingBase> implements BehaviorControl<E> {
    public static final int DEFAULT_DURATION = 60;
    protected final Map<MemoryModuleType<?>, MemoryStatus> entryCondition;
    private Behavior.Status status = Behavior.Status.STOPPED;
    private long endTimestamp;
    private final int minDuration;
    private final int maxDuration;

    public Behavior(Map<MemoryModuleType<?>, MemoryStatus> entryCondition) {
        this(entryCondition, DEFAULT_DURATION);
    }

    public Behavior(Map<MemoryModuleType<?>, MemoryStatus> entryCondition, int timeOutDuration) {
        this(entryCondition, timeOutDuration, timeOutDuration);
    }

    public Behavior(Map<MemoryModuleType<?>, MemoryStatus> entryCondition, int minDuration, int maxDuration) {
        if (minDuration < 0 || maxDuration < minDuration) throw new IllegalArgumentException("Invalid duration range");
        this.minDuration = minDuration;
        this.maxDuration = maxDuration;
        this.entryCondition = Map.copyOf(entryCondition);
    }

    @Override
    public Behavior.Status getStatus() {
        return this.status;
    }

    @Override
    public Set<MemoryModuleType<?>> getRequiredMemories() {
        return this.entryCondition.keySet();
    }

    @Override
    public final boolean tryStart(WorldServer level, E body, long timestamp) {
        if (this.hasRequiredMemories(body) && this.checkExtraStartConditions(level, body)) {
            this.status = Behavior.Status.RUNNING;
            int duration = this.minDuration + (int)level.rand.nextLong((long)this.maxDuration + 1 - this.minDuration);
            this.endTimestamp = timestamp + duration;
            this.start(level, body, timestamp);
            return true;
        } else {
            return false;
        }
    }

    protected void start(WorldServer level, E body, long timestamp) {
    }

    @Override
    public final void tickOrStop(WorldServer level, E body, long timestamp) {
        if (!this.timedOut(timestamp) && this.canStillUse(level, body, timestamp)) {
            this.tick(level, body, timestamp);
        } else {
            this.doStop(level, body, timestamp);
        }
    }

    protected void tick(WorldServer level, E body, long timestamp) {
    }

    @Override
    public final void doStop(WorldServer level, E body, long timestamp) {
        this.status = Behavior.Status.STOPPED;
        this.stop(level, body, timestamp);
    }

    protected void stop(WorldServer level, E body, long timestamp) {
    }

    protected boolean canStillUse(WorldServer level, E body, long timestamp) {
        return false;
    }

    protected boolean timedOut(long timestamp) {
        return timestamp > this.endTimestamp;
    }

    protected boolean checkExtraStartConditions(WorldServer level, E body) {
        return true;
    }

    @Override
    public String debugString() {
        return this.getClass().getSimpleName();
    }

    protected boolean hasRequiredMemories(E body) {
        for (Entry<MemoryModuleType<?>, MemoryStatus> entry : this.entryCondition.entrySet()) {
            MemoryModuleType<?> memoryType = entry.getKey();
            MemoryStatus requiredStatus = entry.getValue();
            if (!Brain.of(body).checkMemory(memoryType, requiredStatus)) {
                return false;
            }
        }

        return true;
    }

    public enum Status {
        STOPPED,
        RUNNING;
    }
}

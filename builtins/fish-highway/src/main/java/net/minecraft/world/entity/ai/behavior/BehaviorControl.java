package net.minecraft.world.entity.ai.behavior;

import java.util.Set;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public interface BehaviorControl<E extends EntityLivingBase> {
    Behavior.Status getStatus();

    Set<MemoryModuleType<?>> getRequiredMemories();

    boolean tryStart(WorldServer level, E body, long timestamp);

    void tickOrStop(WorldServer level, E body, long timestamp);

    void doStop(WorldServer level, E body, long timestamp);

    String debugString();
}

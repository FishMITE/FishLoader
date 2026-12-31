package net.minecraft.world.entity.ai.sensing;

import com.google.common.collect.ImmutableSet;
import java.util.Set;
import net.minecraft.WorldServer;
import net.minecraft.util.Unit;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class IsInWaterSensor extends Sensor<EntityLivingBase> {
    @Override
    public Set<MemoryModuleType<?>> requires() {
        return ImmutableSet.of(MemoryModuleType.IS_IN_WATER);
    }

    @Override
    protected void doTick(WorldServer level, EntityLivingBase body) {
        if (body.isInWater()) {
            net.minecraft.world.entity.ai.Brain.of(body).setMemory(MemoryModuleType.IS_IN_WATER, Unit.INSTANCE);
        } else {
            net.minecraft.world.entity.ai.Brain.of(body).eraseMemory(MemoryModuleType.IS_IN_WATER);
        }
    }
}

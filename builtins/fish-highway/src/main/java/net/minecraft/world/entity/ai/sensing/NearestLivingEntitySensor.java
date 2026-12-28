package net.minecraft.world.entity.ai.sensing;

import com.google.common.collect.ImmutableSet;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;

public class NearestLivingEntitySensor<T extends EntityLivingBase> extends Sensor<T> {
    @Override
    protected void doTick(WorldServer level, T body) {
        double followRange = body.getEntityAttributeValue(Attributes.FOLLOW_RANGE.value());
        var box = body.boundingBox.expand(followRange, followRange, followRange);
        List<EntityLivingBase> livingEntities = ((List<?>) level.getEntitiesWithinAABB(EntityLivingBase.class, box)).stream()
            .map(EntityLivingBase.class::cast)
            .filter(other -> other != body && other.isEntityAlive())
            .sorted(Comparator.comparingDouble(body::getDistanceSqToEntity)).toList();
        Brain<?> brain = Brain.of(body);
        brain.setMemory(MemoryModuleType.NEAREST_LIVING_ENTITIES, livingEntities);
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES, new NearestVisibleLivingEntities(level, body, livingEntities));
    }

    @Override
    public Set<MemoryModuleType<?>> requires() {
        return ImmutableSet.of(MemoryModuleType.NEAREST_LIVING_ENTITIES, MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES);
    }
}

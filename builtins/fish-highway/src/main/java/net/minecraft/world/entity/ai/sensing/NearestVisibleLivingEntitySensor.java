package net.minecraft.world.entity.ai.sensing;

import java.util.Optional;
import java.util.Set;
import net.minecraft.WorldServer;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;

public abstract class NearestVisibleLivingEntitySensor extends Sensor<EntityLivingBase> {
    protected abstract boolean isMatchingEntity(final WorldServer level, EntityLivingBase body, EntityLivingBase mob);

    protected abstract MemoryModuleType<EntityLivingBase> getMemoryToSet();

    @Override
    public Set<MemoryModuleType<?>> requires() {
        return Set.of(this.getMemoryToSet(), MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES);
    }

    @Override
    protected void doTick(WorldServer level, EntityLivingBase body) {
        net.minecraft.world.entity.ai.Brain.of(body).setMemory(this.getMemoryToSet(), this.getNearestEntity(level, body));
    }

    private Optional<EntityLivingBase> getNearestEntity(WorldServer level, EntityLivingBase body) {
        return this.getVisibleEntities(body).flatMap(livingEntities -> livingEntities.findClosest(mob -> this.isMatchingEntity(level, body, mob)));
    }

    protected Optional<NearestVisibleLivingEntities> getVisibleEntities(EntityLivingBase body) {
        return net.minecraft.world.entity.ai.Brain.of(body).getMemory(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES);
    }
}

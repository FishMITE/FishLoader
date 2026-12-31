package net.minecraft.world.entity.ai.sensing;

import com.google.common.collect.ImmutableSet;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.EntityItem;

public class NearestItemSensor extends Sensor<Mob> {
    private static final long XZ_RANGE = 32L;
    private static final long Y_RANGE = 16L;
    public static final int MAX_DISTANCE_TO_WANTED_ITEM = 32;

    @Override
    public Set<MemoryModuleType<?>> requires() {
        return ImmutableSet.of(MemoryModuleType.NEAREST_VISIBLE_WANTED_ITEM);
    }

    protected void doTick(WorldServer level, Mob body) {
        Brain<?> brain = net.minecraft.world.entity.ai.Brain.of(body);
        Optional<EntityItem> nearestVisibleLovedItem = ((List<?>)level.getEntitiesWithinAABB(
                EntityItem.class, body.boundingBox.expand(XZ_RANGE, Y_RANGE, XZ_RANGE))).stream()
                .map(EntityItem.class::cast)
                .filter(item -> !item.isDead && body.getDistanceSqToEntity(item) < MAX_DISTANCE_TO_WANTED_ITEM * MAX_DISTANCE_TO_WANTED_ITEM)
                .filter(item -> body.wantsToPickUp(level, item.getEntityItem()))
                .filter(body.getSensing()::hasLineOfSight)
                .min(Comparator.comparingDouble(body::getDistanceSqToEntity));
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_WANTED_ITEM, nearestVisibleLovedItem);
    }
}

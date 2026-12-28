package net.minecraft.world.entity.ai.memory;

import com.google.common.collect.Iterables;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.sensing.Sensor;

public class NearestVisibleLivingEntities {
    private static final NearestVisibleLivingEntities EMPTY = new NearestVisibleLivingEntities();
    private final List<EntityLivingBase> nearbyEntities;
    private final Predicate<EntityLivingBase> lineOfSightTest;

    private NearestVisibleLivingEntities() {
        this.nearbyEntities = List.of();
        this.lineOfSightTest = ignored -> false;
    }

    public NearestVisibleLivingEntities(WorldServer level, EntityLivingBase body, List<EntityLivingBase> livingEntities) {
        this.nearbyEntities = livingEntities;
        var cache = new IdentityHashMap<EntityLivingBase, Boolean>(livingEntities.size());
        Predicate<EntityLivingBase> targetTest = targetEntity -> Sensor.isEntityTargetable(level, body, targetEntity);
        this.lineOfSightTest = otherEntity -> otherEntity.worldObj == level && otherEntity.isEntityAlive()
                && cache.computeIfAbsent(otherEntity, targetTest::test);
    }

    public static NearestVisibleLivingEntities empty() {
        return EMPTY;
    }

    public List<EntityLivingBase> nearbyEntities() {
        return this.nearbyEntities;
    }

    public Optional<EntityLivingBase> findClosest(Predicate<EntityLivingBase> filter) {
        for (EntityLivingBase nearbyEntity : this.nearbyEntities) {
            if (filter.test(nearbyEntity) && this.lineOfSightTest.test(nearbyEntity)) {
                return Optional.of(nearbyEntity);
            }
        }

        return Optional.empty();
    }

    public Iterable<EntityLivingBase> findAll(Predicate<EntityLivingBase> filter) {
        return Iterables.filter(this.nearbyEntities, entity -> filter.test(entity) && this.lineOfSightTest.test(entity));
    }

    public Stream<EntityLivingBase> find(Predicate<EntityLivingBase> filter) {
        return this.nearbyEntities.stream().filter(entity -> filter.test(entity) && this.lineOfSightTest.test(entity));
    }

    public boolean contains(EntityLivingBase targetEntity) {
        return this.nearbyEntities.contains(targetEntity) && this.lineOfSightTest.test(targetEntity);
    }

    public boolean contains(Predicate<EntityLivingBase> filter) {
        for (EntityLivingBase nearbyEntity : this.nearbyEntities) {
            if (filter.test(nearbyEntity) && this.lineOfSightTest.test(nearbyEntity)) {
                return true;
            }
        }

        return false;
    }
}

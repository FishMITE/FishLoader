package net.minecraft.world.entity.ai.sensing;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.WorldServer;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class MobSensor<T extends EntityLivingBase> extends Sensor<T> {
    private final BiPredicate<T, EntityLivingBase> mobTest;
    private final Predicate<T> readyTest;
    private final MemoryModuleType<Boolean> toSet;
    private final int memoryTimeToLive;

    public MobSensor(int scanRate, BiPredicate<T, EntityLivingBase> mobTest, Predicate<T> readyTest, MemoryModuleType<Boolean> toSet, int memoryTimeToLive) {
        super(scanRate);
        this.mobTest = mobTest;
        this.readyTest = readyTest;
        this.toSet = toSet;
        this.memoryTimeToLive = memoryTimeToLive;
    }

    @Override
    protected void doTick(WorldServer level, T body) {
        if (!this.readyTest.test(body)) {
            this.clearMemory(body);
        } else {
            this.checkForMobsNearby(body);
        }
    }

    @Override
    public Set<MemoryModuleType<?>> requires() {
        return Set.of(MemoryModuleType.NEAREST_LIVING_ENTITIES, this.toSet);
    }

    public void checkForMobsNearby(T body) {
        Optional<List<EntityLivingBase>> livingEntitiesMemory = net.minecraft.world.entity.ai.Brain.of(body).getMemory(MemoryModuleType.NEAREST_LIVING_ENTITIES);
        if (!livingEntitiesMemory.isEmpty()) {
            boolean mobPresent = livingEntitiesMemory.get().stream().anyMatch(entity -> this.mobTest.test(body, entity));
            if (mobPresent) {
                this.mobDetected(body);
            }
        }
    }

    public void mobDetected(T body) {
        net.minecraft.world.entity.ai.Brain.of(body).setMemoryWithExpiry(this.toSet, true, this.memoryTimeToLive);
    }

    public void clearMemory(T body) {
        net.minecraft.world.entity.ai.Brain.of(body).eraseMemory(this.toSet);
    }
}

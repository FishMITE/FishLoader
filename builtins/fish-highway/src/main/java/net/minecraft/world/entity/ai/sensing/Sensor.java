package net.minecraft.world.entity.ai.sensing;

import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public abstract class Sensor<E extends EntityLivingBase> {
    private static final int DEFAULT_SCAN_RATE = 20;
    private final int scanRate;
    private long timeToTick;

    public Sensor(int scanRate) {
        if (scanRate <= 0) throw new IllegalArgumentException("scanRate must be positive");
        this.scanRate = scanRate;
    }

    public Sensor() {
        this(DEFAULT_SCAN_RATE);
    }

    public void randomlyDelayStart(Random randomSource) {
        this.timeToTick = randomSource.nextInt(this.scanRate);
    }

    public final void tick(WorldServer level, E body) {
        if (--this.timeToTick <= 0L) {
            this.timeToTick = this.scanRate;
            this.doTick(level, body);
        }
    }

    protected abstract void doTick(final WorldServer level, final E body);

    public abstract Set<MemoryModuleType<?>> requires();

    public static boolean isEntityTargetable(WorldServer level, EntityLivingBase body, EntityLivingBase target) {
        return body != target && target.worldObj == level && target.isEntityAlive() && body.canSeeEntity(target);
    }

    public static boolean isEntityAttackable(WorldServer level, EntityLivingBase body, EntityLivingBase target) {
        return isEntityAttackableIgnoringLineOfSight(level, body, target) && body.canSeeEntity(target);
    }

    public static BiPredicate<WorldServer, EntityLivingBase> wasEntityAttackableLastNTicks(EntityLivingBase body, int ticks) {
        return rememberPositives(ticks, (level, target) -> isEntityAttackable(level, body, target));
    }

    public static boolean isEntityAttackableIgnoringLineOfSight(WorldServer level, EntityLivingBase body, EntityLivingBase target) {
        return body != target && target.worldObj == level && target.isEntityAlive()
            && !body.isOnSameTeam(target)
            && (!(body instanceof net.minecraft.EntityLiving mob) || mob.canAttackClass(target.getClass()))
            && !(target instanceof net.minecraft.EntityPlayer player && player.capabilities.disableDamage);
    }

    public static <T, U> BiPredicate<T, U> rememberPositives(int invocations, BiPredicate<T, U> predicate) {
        AtomicInteger positivesLeft = new AtomicInteger(0);
        return (t, u) -> {
            if (predicate.test(t, u)) {
                positivesLeft.set(invocations);
                return true;
            } else {
                return positivesLeft.decrementAndGet() >= 0;
            }
        };
    }
}

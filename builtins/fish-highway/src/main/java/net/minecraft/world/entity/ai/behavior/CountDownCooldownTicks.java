package net.minecraft.world.entity.ai.behavior;

import com.google.common.collect.ImmutableMap;
import java.util.Optional;
import net.minecraft.WorldServer;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

public class CountDownCooldownTicks extends Behavior<EntityLivingBase> {
    private final MemoryModuleType<Integer> cooldownTicks;

    public CountDownCooldownTicks(MemoryModuleType<Integer> cooldownTicks) {
        super(ImmutableMap.of(cooldownTicks, MemoryStatus.VALUE_PRESENT));
        this.cooldownTicks = cooldownTicks;
    }

    private Optional<Integer> getCooldownTickMemory(EntityLivingBase body) {
        return net.minecraft.world.entity.ai.Brain.of(body).getMemory(this.cooldownTicks);
    }

    @Override
    protected boolean timedOut(long timestamp) {
        return false;
    }

    @Override
    protected boolean canStillUse(WorldServer level, EntityLivingBase body, long timestamp) {
        Optional<Integer> calmDownTicks = this.getCooldownTickMemory(body);
        return calmDownTicks.isPresent() && calmDownTicks.get() > 0;
    }

    @Override
    protected void tick(WorldServer level, EntityLivingBase body, long timestamp) {
        Optional<Integer> calmDownTicks = this.getCooldownTickMemory(body);
        net.minecraft.world.entity.ai.Brain.of(body).setMemory(this.cooldownTicks, calmDownTicks.get() - 1);
    }

    @Override
    protected void stop(WorldServer level, EntityLivingBase body, long timestamp) {
        net.minecraft.world.entity.ai.Brain.of(body).eraseMemory(this.cooldownTicks);
    }
}

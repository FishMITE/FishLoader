package net.minecraft.world.entity.ai.behavior;

import com.google.common.collect.ImmutableMap;
import net.minecraft.EntityLiving;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

public class LookAtTargetSink extends Behavior<EntityLiving> {
    public LookAtTargetSink(int minDuration, int maxDuration) {
        super(ImmutableMap.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.VALUE_PRESENT), minDuration, maxDuration);
    }

    protected boolean canStillUse(WorldServer level, EntityLiving body, long timestamp) {
        return Brain.of(body).getMemory(MemoryModuleType.LOOK_TARGET).filter(pos -> pos.isVisibleBy(body)).isPresent();
    }

    protected void stop(WorldServer level, EntityLiving body, long timestamp) {
        Brain.of(body).eraseMemory(MemoryModuleType.LOOK_TARGET);
    }

    protected void tick(WorldServer level, EntityLiving body, long timestamp) {
        Brain.of(body).getMemory(MemoryModuleType.LOOK_TARGET).ifPresent(target -> {
            var pos = target.currentPosition();
            body.getLookHelper().setLookPosition(pos.xCoord, pos.yCoord, pos.zCoord, 30, 30);
        });
    }
}

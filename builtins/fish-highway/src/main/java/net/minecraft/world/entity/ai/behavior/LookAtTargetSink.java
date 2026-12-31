package net.minecraft.world.entity.ai.behavior;

import com.google.common.collect.ImmutableMap;
import net.minecraft.EntityLiving;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

public class LookAtTargetSink extends Behavior<EntityLiving> {
    private PositionTracker tracked;

    public LookAtTargetSink(int minDuration, int maxDuration) {
        super(ImmutableMap.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.VALUE_PRESENT), minDuration, maxDuration);
    }

    protected void start(WorldServer level, EntityLiving body, long timestamp) {
        tracked = Brain.of(body).getMemory(MemoryModuleType.LOOK_TARGET).orElseThrow();
    }

    protected boolean canStillUse(WorldServer level, EntityLiving body, long timestamp) {
        return Brain.of(body).getMemory(MemoryModuleType.LOOK_TARGET).filter(pos -> pos.isVisibleBy(body)).isPresent();
    }

    protected void stop(WorldServer level, EntityLiving body, long timestamp) {
        var brain = Brain.of(body);
        if (brain.getMemory(MemoryModuleType.LOOK_TARGET).orElse(null) == tracked)
            brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
        tracked = null;
    }

    protected void tick(WorldServer level, EntityLiving body, long timestamp) {
        Brain.of(body).getMemory(MemoryModuleType.LOOK_TARGET).ifPresent(target -> {
            tracked = target;
            var pos = target.currentPosition();
            if (body instanceof net.minecraft.world.entity.Mob mob)
                mob.getLookControl().setLookAt(pos.x, pos.y, pos.z);
            else body.getLookHelper().setLookPosition(pos.x, pos.y, pos.z, 30, 30);
        });
    }
}

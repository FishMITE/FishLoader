package net.minecraft.world.entity.ai.sensing;

import java.util.Set;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;

public final class AdultSensor extends Sensor<EntityLivingBase> {
    public Set<MemoryModuleType<?>> requires() { return Set.of(NEAREST_VISIBLE_LIVING_ENTITIES, NEAREST_VISIBLE_ADULT); }

    protected void doTick(WorldServer world, EntityLivingBase body) {
        var brain = Brain.of(body);
        var type = org.moddedmite.fishloader.builtin.highway.game.Highway.getEntityType(body.getClass());
        brain.setMemory(NEAREST_VISIBLE_ADULT, brain.getMemory(NEAREST_VISIBLE_LIVING_ENTITIES)
                .flatMap(nearby -> nearby.findClosest(e -> (type.isEmpty() ? e.getClass() == body.getClass()
                        : type.equals(org.moddedmite.fishloader.builtin.highway.game.Highway.getEntityType(e.getClass()))) && e.isEntityAlive()
                        && e.worldObj == world && !e.isChild())));
    }
}

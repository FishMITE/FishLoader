package net.minecraft.world.entity.ai.sensing;

import java.util.Set;
import net.minecraft.*;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;

public final class HurtBySensor extends Sensor<EntityLivingBase> {
    public HurtBySensor() { super(1); }
    public Set<MemoryModuleType<?>> requires() { return Set.of(HURT_BY, HURT_BY_ENTITY); }

    public static void record(EntityLiving mob, DamageSource source) {
        var brain = Brain.of(mob);
        brain.setMemoryWithExpiry(HURT_BY, source, 40);
        if (source.getResponsibleEntity() instanceof EntityLivingBase attacker && attacker != mob)
            brain.setMemoryWithExpiry(HURT_BY_ENTITY, attacker, 100);
    }

    protected void doTick(WorldServer world, EntityLivingBase body) {
        var brain = Brain.of(body);
        if (body instanceof EntityLiving mob && mob instanceof org.moddedmite.fishloader.builtin.highway.game.entity.ai.BrainAccess access) {
            var source = access.highway$brainRuntime().consume(world);
            if (source != null) record(mob, source);
        }
        var attacker = brain.getMemory(HURT_BY_ENTITY).orElse(null);
        if (attacker != null && (!attacker.isEntityAlive() || attacker.worldObj != world)) brain.eraseMemory(HURT_BY_ENTITY);
    }
}

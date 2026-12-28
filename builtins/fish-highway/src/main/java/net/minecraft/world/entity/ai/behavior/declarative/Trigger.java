package net.minecraft.world.entity.ai.behavior.declarative;

import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;

public interface Trigger<E extends EntityLivingBase> {
    boolean trigger(final WorldServer level, final E body, final long timestamp);
}

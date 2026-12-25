package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.EntityLivingBase;
import net.minecraft.EntityThrowable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityThrowable.class)
public interface ThrowableAccessor {
    @Accessor("thrower")
    void highway$setThrower(EntityLivingBase owner);
}

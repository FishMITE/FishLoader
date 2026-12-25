package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntitySizeAccessor {
    @Invoker("setSize")
    void highway$setSize(float width, float height);
}

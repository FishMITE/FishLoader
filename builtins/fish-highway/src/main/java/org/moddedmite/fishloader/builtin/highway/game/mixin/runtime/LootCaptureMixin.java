package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Entity;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Capture before the living drops and join events. Replayed entities go through both normally.
@Mixin(value = World.class, priority = 1100)
public abstract class LootCaptureMixin {
    @Inject(method = "spawnEntityInWorld", at = @At("HEAD"), cancellable = true)
    private void highway$capture(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (LootPacks.capture((World)(Object)this, entity)) cir.setReturnValue(true);
    }
}

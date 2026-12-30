package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(EntityFireworkRocket.class)
abstract class RocketStack {
    // The launcher decrements its stack after construction. The watcher and save must own one rocket.
    @ModifyArg(method="<init>(Lnet/minecraft/World;DDDLnet/minecraft/ItemStack;)V",
            at=@At(value="INVOKE", target="Lnet/minecraft/DataWatcher;updateObject(ILjava/lang/Object;)V"), index=1)
    private Object highway$launch(Object value) {
        return ((ItemStack)value).copy().setStackSize(1);
    }
}

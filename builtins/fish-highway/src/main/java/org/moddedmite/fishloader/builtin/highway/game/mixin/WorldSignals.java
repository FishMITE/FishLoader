package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(WorldServer.class)
public abstract class WorldSignals {
    @Inject(method="flush",at=@At("RETURN"))
    private void fish$detach(CallbackInfo ci) {
        net.minecraft.world.level.gameevent.GameEvent.unload((WorldServer)(Object)this);
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.level.gameevent.GameEvent;

@Mixin(Chunk.class)
public abstract class GameListeners {
    @Inject(method="onChunkUnload",at=@At("HEAD"))
    private void fish$unload(CallbackInfo ci) {
        Chunk chunk = (Chunk)(Object)this;
        if (!chunk.worldObj.isRemote) GameEvent.unload(chunk);
    }
}

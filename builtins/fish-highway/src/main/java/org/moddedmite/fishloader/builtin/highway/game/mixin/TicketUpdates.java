package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.WorldServer.class, priority=1100)
public abstract class TicketUpdates {
    @Inject(method="tick", at=@At("HEAD"))
    private void fish$expire(CallbackInfo ci) { ForcedChunkManager.tick((WorldServer)(Object)this); }
    // Preserve the actual empty-world age so the last release restores sleep immediately.
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="updateEntities",
            at=@At(value="FIELD", target="Lnet/minecraft/WorldServer;updateEntityTick:I", opcode=180))
    private int fish$active(int age) {
        return age >= 1200 && ForcedChunkManager.hasForcedChunks((WorldServer)(Object)this) ? 1199 : age;
    }
}

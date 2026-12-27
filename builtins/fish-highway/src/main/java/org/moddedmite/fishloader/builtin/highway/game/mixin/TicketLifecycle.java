package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.server.MinecraftServer.class, priority=1100)
public abstract class TicketLifecycle {
    @Unique private WorldServer[] fish$levels;
    @Inject(method="initialWorldChunkLoad", at=@At("HEAD"))
    private void fish$bind(CallbackInfo ci) {
        fish$levels = ((net.minecraft.server.MinecraftServer)(Object)this).worldServers.clone();
        try {
            for (var level : fish$levels) if (level != null) ForcedChunkManager.bind(level);
        } catch (RuntimeException | Error failure) {
            fish$clear(ci);
            throw failure;
        }
    }
    @Inject(method="stopServer", at=@At("RETURN"))
    private void fish$clear(CallbackInfo ci) {
        if (fish$levels != null) for (var level : fish$levels) if (level != null) ForcedChunkManager.unload(level);
        fish$levels = null;
    }
}

package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.PlayerManager.class, priority=1100)
public abstract class TicketWatchers implements ForcedChunkManager.Watchers {
    @Shadow @Final private LongHashMap playerInstances;
    public boolean fish$watching(int x, int z) {
        // Same offset encoding as PlayerManager.getOrCreateChunkWatcher.
        return playerInstances.getValueByKey((x + 2147483647L) | ((z + 2147483647L) << 32)) != null;
    }
}

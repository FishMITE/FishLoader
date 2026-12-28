package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.PlayerManager.class, priority=1100)
public abstract class TicketWatchers implements ForcedChunkManager.Watchers {
    @Shadow @Final private LongHashMap playerInstances;
    @Shadow @Final private List<?> players;

    @Inject(method="markBlockForUpdate",at=@At("HEAD"),cancellable=true)
    private void highway$extendedChange(int x,int y,int z,CallbackInfo ci) {
        var world = ((PlayerManager)(Object)this).getWorldServer();
        if (!(world.provider instanceof Dimensions.Provider)) return;
        ci.cancel();
        for (Object entity : players) {
            if (entity instanceof ServerPlayer player && !(player instanceof FakePlayer) && player.playerNetServerHandler!=null)
                PayloadSession.of(player.playerNetServerHandler.netManager)
                        .changedBlock(world.getDimensionId(),x,y,z);
        }
    }
    public boolean fish$watching(int x, int z) {
        // Same offset encoding as PlayerManager.getOrCreateChunkWatcher.
        return playerInstances.getValueByKey((x + 2147483647L) | ((z + 2147483647L) << 32)) != null;
    }
}

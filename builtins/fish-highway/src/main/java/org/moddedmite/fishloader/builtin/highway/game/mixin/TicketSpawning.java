package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.SpawnerAnimals.class, priority=1100)
public abstract class TicketSpawning {
    @Shadow private HashMap<ChunkCoordIntPair, Boolean> eligibleChunksForSpawning;
    @Redirect(method="performRandomLivingEntitySpawning", at=@At(value="INVOKE", target="Ljava/util/List;size()I"))
    private int fish$allow(List<?> players, WorldServer level) {
        return players.isEmpty() && !ForcedChunkManager.targets(level, true).isEmpty() ? 1 : players.size();
    }
    @Inject(method="setEligibleChunksForSpawning", at=@At("RETURN"))
    private void fish$include(WorldServer level, boolean flag, CallbackInfo ci) {
        for (long pos : ForcedChunkManager.targets(level, true))
            eligibleChunksForSpawning.put(new ChunkCoordIntPair((int)pos, (int)(pos >> 32)), false);
    }
}

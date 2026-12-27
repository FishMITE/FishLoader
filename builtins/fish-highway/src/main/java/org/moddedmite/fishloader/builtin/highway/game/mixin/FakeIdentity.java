package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.Entity.class, priority=1100)
public abstract class FakeIdentity implements FakePlayer.Identity {
    @Shadow private UUID entityUniqueID;
    public void fish$uuid(UUID id) {
        if (!((Object)this instanceof FakePlayer)) throw new IllegalStateException();
        entityUniqueID = id;
    }
}

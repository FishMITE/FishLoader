package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;

@Mixin(ServerPlayer.class)
public interface MenuPlayer {
    @Invoker("incrementWindowID") void highway$next();
    @Accessor("currentWindowId") int highway$id();
}

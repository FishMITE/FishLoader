package org.moddedmite.fishloader.builtin.highway.game.events;

import java.io.File;
import net.minecraft.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public interface PlayerFiles {
    File highway$playersDirectory();

    default void highway$loaded(ServerPlayer player) {
        EVENT_BUS.post(new PlayerEvent.LoadFromFile(player, highway$playersDirectory(), player.getUniqueID().toString()));
    }
}

package net.neoforged.neoforge.common.extensions;

import java.util.OptionalInt;
import net.minecraft.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.moddedmite.fishloader.builtin.highway.game.network.MenuSync;

public interface IPlayerExtension {
    default boolean isFakePlayer() { return false; }
    default OptionalInt openMenu(MenuProvider provider) {
        return MenuSync.open((ServerPlayer)(Object)this, provider);
    }
}

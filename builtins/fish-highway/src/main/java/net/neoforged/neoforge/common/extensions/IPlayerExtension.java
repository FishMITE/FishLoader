package net.neoforged.neoforge.common.extensions;

import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.Curse;
import net.minecraft.ServerPlayer;
import net.minecraft.WorldServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.MenuProvider;
import org.moddedmite.fishloader.builtin.highway.game.network.MenuSync;

public interface IPlayerExtension {
    default boolean isFakePlayer() { return false; }
    default OptionalInt openMenu(MenuProvider provider) {
        return MenuSync.open((ServerPlayer)(Object)this, provider);
    }

    default boolean applyCurse(Curse curse, int delayTicks) {
        return applyCurse(curse, delayTicks, new UUID(0L, 0L));
    }

    default boolean applyCurse(Curse curse, int delayTicks, UUID source) {
        Objects.requireNonNull(curse);
        Objects.requireNonNull(source);
        if (delayTicks < 0) throw new IllegalArgumentException("Negative curse delay: " + delayTicks);
        var def = ((ICurseExtension) (Object) curse).definition();
        if (BuiltInRegistries.CURSE.getKey(def) == null) {
            throw new IllegalArgumentException("Unregistered curse " + curse);
        }
        var player = (ServerPlayer) (Object) this;
        if (player.is_cursed || player.hasCursePending()) return false;
        var world = (WorldServer) player.worldObj;
        @SuppressWarnings("unchecked")
        var curses = (java.util.List<Curse>) world.getWorldInfo().getCurses();
        curses.add(new Curse(player.getEntityName(), source, def, world.getTotalWorldTime() + delayTicks, false, false));
        return true;
    }

    default void removeCurses() {
        var player = (ServerPlayer) (Object) this;
        ((WorldServer) player.worldObj).removeCursesFromPlayer(player);
    }
}

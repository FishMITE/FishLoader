package net.neoforged.neoforge.data.loading;

import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public abstract class DatagenModLoader {
    public static boolean isRunningDataGen() {
        return RegistryBootstrap.isRunningDataGen();
    }
}

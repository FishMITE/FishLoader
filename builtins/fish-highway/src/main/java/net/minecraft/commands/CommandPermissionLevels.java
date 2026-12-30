package net.minecraft.commands;

import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.Permissions;

public final class CommandPermissionLevels {
    // MITE 3-tier permission checks
    public static final PermissionCheck LEVEL_EVERYONE = PermissionCheck.AlwaysPass.INSTANCE;
    public static final PermissionCheck LEVEL_SERVER = new PermissionCheck.Require(Permissions.SERVER);
    public static final PermissionCheck LEVEL_DEV = new PermissionCheck.Require(Permissions.DEV);

    // Minecraft 26.4 compatibility aliases mapped onto MITE tiers
    public static final PermissionCheck LEVEL_ALL = LEVEL_EVERYONE;
    public static final PermissionCheck LEVEL_MODERATORS = LEVEL_SERVER;
    public static final PermissionCheck LEVEL_GAMEMASTERS = LEVEL_DEV;
    public static final PermissionCheck LEVEL_ADMINS = LEVEL_SERVER;
    public static final PermissionCheck LEVEL_OWNERS = LEVEL_SERVER;

    private CommandPermissionLevels() {}

    public static PermissionCheck forLevel(PermissionLevel level) {
        return switch (level) {
            case EVERYONE -> LEVEL_EVERYONE;
            case SERVER -> LEVEL_SERVER;
            case DEV -> LEVEL_DEV;
        };
    }

    public static PermissionCheck forLevel(int level) {
        return forLevel(PermissionLevel.fromVanillaLevel(level));
    }
}

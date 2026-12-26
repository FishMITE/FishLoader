package net.minecraft.commands;

import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

public final class CommandPermissionLevels {
    public static final PermissionCheck LEVEL_ALL = PermissionCheck.AlwaysPass.INSTANCE;
    public static final PermissionCheck LEVEL_MODERATORS = new PermissionCheck.Require(Permissions.COMMANDS_MODERATOR);
    public static final PermissionCheck LEVEL_GAMEMASTERS = new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER);
    public static final PermissionCheck LEVEL_ADMINS = new PermissionCheck.Require(Permissions.COMMANDS_ADMIN);
    public static final PermissionCheck LEVEL_OWNERS = new PermissionCheck.Require(Permissions.COMMANDS_OWNER);

    private CommandPermissionLevels() {}

    public static PermissionCheck forLevel(int level) {
        return switch (level) {
            case 0 -> LEVEL_ALL;
            case 1 -> LEVEL_MODERATORS;
            case 2 -> LEVEL_GAMEMASTERS;
            case 3 -> LEVEL_ADMINS;
            default -> level > 3 ? LEVEL_OWNERS : LEVEL_ALL;
        };
    }
}

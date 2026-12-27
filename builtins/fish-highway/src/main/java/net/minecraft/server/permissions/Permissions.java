package net.minecraft.server.permissions;

import java.util.Map;

public final class Permissions {
    public static final Permission COMMANDS_MODERATOR = Permission.Atom.create("commands/moderator");
    public static final Permission COMMANDS_GAMEMASTER = Permission.Atom.create("commands/gamemaster");
    public static final Permission COMMANDS_ADMIN = Permission.Atom.create("commands/admin");
    public static final Permission COMMANDS_OWNER = Permission.Atom.create("commands/owner");

    private static final Map<Permission, Integer> COMMAND_LEVELS = Map.of(
            COMMANDS_MODERATOR, 1,
            COMMANDS_GAMEMASTER, 2,
            COMMANDS_ADMIN, 3,
            COMMANDS_OWNER, 4
    );

    private Permissions() {}

    public static int requiredLevel(Permission permission) {
        return COMMAND_LEVELS.getOrDefault(permission, -1);
    }

    public static Permission forLevel(int level) {
        return switch (level) {
            case 1 -> COMMANDS_MODERATOR;
            case 2 -> COMMANDS_GAMEMASTER;
            case 3 -> COMMANDS_ADMIN;
            case 4 -> COMMANDS_OWNER;
            default -> throw new IllegalArgumentException("Unsupported command permission level: " + level);
        };
    }
}

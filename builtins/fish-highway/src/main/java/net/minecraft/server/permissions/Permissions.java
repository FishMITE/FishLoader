package net.minecraft.server.permissions;

public final class Permissions {
    public static final Permission ALL = new Permission.HasCommandLevel(PermissionLevel.ALL);
    public static final Permission COMMANDS_MODERATOR = new Permission.HasCommandLevel(PermissionLevel.MODERATORS);
    public static final Permission COMMANDS_GAMEMASTER = new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS);
    public static final Permission COMMANDS_ADMIN = new Permission.HasCommandLevel(PermissionLevel.ADMINS);
    public static final Permission COMMANDS_OWNER = new Permission.HasCommandLevel(PermissionLevel.OWNERS);
    public static final Permission COMMANDS_ENTITY_SELECTORS = Permission.Atom.create("commands/entity_selectors");

    private Permissions() {}

    public static Permission forLevel(PermissionLevel level) {
        return switch (level) {
            case ALL -> ALL;
            case MODERATORS -> COMMANDS_MODERATOR;
            case GAMEMASTERS -> COMMANDS_GAMEMASTER;
            case ADMINS -> COMMANDS_ADMIN;
            case OWNERS -> COMMANDS_OWNER;
        };
    }

    public static boolean has(PermissionSetSupplier supplier, Permission permission) {
        return supplier != null && supplier.permissions().hasPermission(permission);
    }

    public static boolean has(PermissionSetSupplier supplier, PermissionLevel level) {
        return supplier != null && supplier.permissions().hasPermission(forLevel(level));
    }
}

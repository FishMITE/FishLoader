package net.minecraft.server.permissions;

public final class Permissions {
    // MITE 3-tier command permissions
    public static final Permission EVERYONE = new Permission.HasCommandLevel(PermissionLevel.EVERYONE);
    public static final Permission SERVER = new Permission.HasCommandLevel(PermissionLevel.SERVER);
    public static final Permission DEV = new Permission.HasCommandLevel(PermissionLevel.DEV);

    // Fine-grained atomic permissions
    public static final Permission COMMANDS_ENTITY_SELECTORS = Permission.Atom.create("commands/entity_selectors");

    // Minecraft 26.4 compatibility aliases mapped onto MITE tiers
    public static final Permission COMMANDS_MODERATOR = SERVER;
    public static final Permission COMMANDS_GAMEMASTER = DEV;
    public static final Permission COMMANDS_ADMIN = SERVER;
    public static final Permission COMMANDS_OWNER = SERVER;

    private Permissions() {}

    public static int requiredLevel(Permission permission) {
        if (permission instanceof Permission.HasCommandLevel(PermissionLevel level)) {
            return level.id();
        }
        return -1;
    }

    public static Permission forLevel(PermissionLevel level) {
        return switch (level) {
            case EVERYONE -> EVERYONE;
            case SERVER -> SERVER;
            case DEV -> DEV;
        };
    }

    public static Permission forLevel(int level) {
        return forLevel(PermissionLevel.fromVanillaLevel(level));
    }

    public static boolean has(PermissionSetSupplier supplier, Permission permission) {
        return supplier != null && supplier.permissions().hasPermission(permission);
    }

    public static boolean has(PermissionSetSupplier supplier, PermissionLevel level) {
        return supplier != null && supplier.permissions().hasPermission(forLevel(level));
    }
}

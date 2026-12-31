package net.minecraft.server.permissions;

import java.util.Objects;

public final class LevelBasedPermissionSet implements PermissionSet {
    public static final LevelBasedPermissionSet ALL = new LevelBasedPermissionSet(PermissionLevel.ALL);
    public static final LevelBasedPermissionSet MODERATOR = new LevelBasedPermissionSet(PermissionLevel.MODERATORS);
    public static final LevelBasedPermissionSet GAMEMASTER = new LevelBasedPermissionSet(PermissionLevel.GAMEMASTERS);
    public static final LevelBasedPermissionSet ADMIN = new LevelBasedPermissionSet(PermissionLevel.ADMINS);
    public static final LevelBasedPermissionSet OWNER = new LevelBasedPermissionSet(PermissionLevel.OWNERS);

    private final PermissionLevel level;

    private LevelBasedPermissionSet(PermissionLevel level) {
        this.level = Objects.requireNonNull(level, "level");
    }

    public PermissionLevel level() {
        return this.level;
    }

    public static LevelBasedPermissionSet forLevel(PermissionLevel level) {
        return switch (Objects.requireNonNull(level, "level")) {
            case ALL -> ALL;
            case MODERATORS -> MODERATOR;
            case GAMEMASTERS -> GAMEMASTER;
            case ADMINS -> ADMIN;
            case OWNERS -> OWNER;
        };
    }

    @Override
    public boolean hasPermission(Permission permission) {
        if (permission instanceof Permission.HasCommandLevel(PermissionLevel required)) {
            return this.level.isEqualOrHigherThan(required);
        }
        return Permissions.COMMANDS_ENTITY_SELECTORS.equals(permission)
                && level.isEqualOrHigherThan(PermissionLevel.GAMEMASTERS);
    }

    @Override
    public String toString() {
        return "LevelBasedPermissionSet[" + this.level.getSerializedName() + "]";
    }
}

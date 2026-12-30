package net.minecraft.server.permissions;

import java.util.Objects;

public final class LevelBasedPermissionSet implements PermissionSet {
    public static final LevelBasedPermissionSet EVERYONE = new LevelBasedPermissionSet(PermissionLevel.EVERYONE);
    public static final LevelBasedPermissionSet SERVER = new LevelBasedPermissionSet(PermissionLevel.SERVER);
    public static final LevelBasedPermissionSet DEV = new LevelBasedPermissionSet(PermissionLevel.DEV);

    private final PermissionLevel level;

    private LevelBasedPermissionSet(PermissionLevel level) {
        this.level = Objects.requireNonNull(level, "level");
    }

    public PermissionLevel level() {
        return this.level;
    }

    public static LevelBasedPermissionSet forLevel(PermissionLevel level) {
        return switch (Objects.requireNonNull(level, "level")) {
            case EVERYONE -> EVERYONE;
            case SERVER -> SERVER;
            case DEV -> DEV;
        };
    }

    @Override
    public boolean hasPermission(Permission permission) {
        if (this.level == PermissionLevel.DEV) {
            return true;
        }
        if (permission instanceof Permission.HasCommandLevel(PermissionLevel required)) {
            return this.level.isEqualOrHigherThan(required);
        }
        return false;
    }

    @Override
    public String toString() {
        return "LevelBasedPermissionSet[" + this.level.getSerializedName() + "]";
    }
}

package net.minecraft.server.permissions;

@FunctionalInterface
public interface PermissionSet {
    PermissionSet NO_PERMISSIONS = permission -> false;
    PermissionSet ALL_PERMISSIONS = permission -> true;

    boolean hasPermission(Permission permission);

    default PermissionSet union(PermissionSet other) {
        if (this == ALL_PERMISSIONS || other == ALL_PERMISSIONS) {
            return ALL_PERMISSIONS;
        }
        if (this == NO_PERMISSIONS) {
            return other;
        }
        if (other == NO_PERMISSIONS) {
            return this;
        }
        return permission -> this.hasPermission(permission) || other.hasPermission(permission);
    }

    static PermissionSet of(PermissionLevel level) {
        return LevelBasedPermissionSet.forLevel(level);
    }

    static PermissionSet ofLevel(int level) {
        return LevelBasedPermissionSet.forLevel(PermissionLevel.fromVanillaLevel(level));
    }
}

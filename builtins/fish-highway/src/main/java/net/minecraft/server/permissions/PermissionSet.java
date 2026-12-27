package net.minecraft.server.permissions;

@FunctionalInterface
public interface PermissionSet {
    PermissionSet NO_PERMISSIONS = permission -> false;
    PermissionSet ALL_PERMISSIONS = permission -> true;

    boolean hasPermission(Permission permission);

    static PermissionSet ofLevel(int level) {
        if (level <= 0) return NO_PERMISSIONS;
        if (level >= 4) return ALL_PERMISSIONS;
        return permission -> {
            int required = Permissions.requiredLevel(permission);
            return required >= 0 && level >= required;
        };
    }
}

package net.minecraft.server.permissions;

public sealed interface PermissionCheck permits PermissionCheck.AlwaysPass, PermissionCheck.Require {
    boolean check(PermissionSet permissions);

    final class AlwaysPass implements PermissionCheck {
        public static final AlwaysPass INSTANCE = new AlwaysPass();

        private AlwaysPass() {}

        @Override
        public boolean check(PermissionSet permissions) {
            return true;
        }
    }

    record Require(Permission permission) implements PermissionCheck {
        @Override
        public boolean check(PermissionSet permissions) {
            return permissions.hasPermission(this.permission);
        }
    }
}

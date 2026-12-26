package net.minecraft.server.permissions;

@FunctionalInterface
public interface PermissionSetSupplier {
    PermissionSet permissions();
}

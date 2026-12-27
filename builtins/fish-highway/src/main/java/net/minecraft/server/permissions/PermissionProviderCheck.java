package net.minecraft.server.permissions;

import java.util.function.Predicate;

public record PermissionProviderCheck<T extends PermissionSetSupplier>(PermissionCheck test) implements Predicate<T> {
    public static final PermissionProviderCheck<PermissionSetSupplier> ALWAYS_PASS =
            new PermissionProviderCheck<>(PermissionCheck.AlwaysPass.INSTANCE);

    @Override
    public boolean test(T supplier) {
        return this.test.check(supplier.permissions());
    }

    @SuppressWarnings("unchecked")
    public <S extends PermissionSetSupplier> PermissionProviderCheck<S> cast() {
        return (PermissionProviderCheck<S>) this;
    }
}

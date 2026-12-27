package net.minecraft.world.inventory;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.io.IOException;
import net.neoforged.neoforge.network.ExtendedMenuSupplier;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;

public final class MenuType<M extends AbstractContainerMenu> implements IMenuTypeExtension<M> {
    public interface MenuSupplier<M> {
        M create(int id, InventoryPlayer inventory);
    }

    private final MenuSupplier<M> factory;
    public MenuType(MenuSupplier<M> factory) { this.factory = java.util.Objects.requireNonNull(factory); }
    public boolean extended() { return factory instanceof ExtendedMenuSupplier<?>; }
    public M create(int id, InventoryPlayer inv) { return factory.create(id, inv); }
    public M create(int id, InventoryPlayer inv, RegistryFriendlyByteBuf buf) throws IOException {
        if (factory instanceof ExtendedMenuSupplier<M> ext) return ext.create(id, inv, buf);
        return create(id, inv);
    }
}

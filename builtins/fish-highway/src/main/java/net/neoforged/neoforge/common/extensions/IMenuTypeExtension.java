package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.io.IOException;

public interface IMenuTypeExtension<M> {
    static <T extends AbstractContainerMenu> MenuType<T> create(net.neoforged.neoforge.network.ExtendedMenuSupplier<T> factory) {
        return new MenuType<>(factory);
    }
    M create(int id, InventoryPlayer inv, RegistryFriendlyByteBuf buf) throws IOException;
}

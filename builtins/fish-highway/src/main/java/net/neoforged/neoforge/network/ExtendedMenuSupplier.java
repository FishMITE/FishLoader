package net.neoforged.neoforge.network;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.io.IOException;

public interface ExtendedMenuSupplier<M extends AbstractContainerMenu> extends MenuType.MenuSupplier<M> {
    M create(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf buf) throws IOException;
    default M create(int id, InventoryPlayer inv) { return createWithoutData(id, inv); }
    private M createWithoutData(int id, InventoryPlayer inv) {
        try { return create(id, inv, null); }
        catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}

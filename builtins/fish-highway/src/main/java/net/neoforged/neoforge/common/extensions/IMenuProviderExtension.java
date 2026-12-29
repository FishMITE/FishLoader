package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import java.io.IOException;

public interface IMenuProviderExtension {
    default void writeClientSideData(ServerPlayer player, AbstractContainerMenu menu, RegistryFriendlyByteBuf buf) throws IOException {
        writeClientSideData(menu, buf);
    }
    default void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buf) throws IOException {}

    /** Skip the close packet to switch screens without recentering the cursor. */
    default boolean shouldTriggerClientSideContainerClosingOnOpen() { return true; }
}

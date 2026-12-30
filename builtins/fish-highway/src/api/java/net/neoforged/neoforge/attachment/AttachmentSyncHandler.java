package net.neoforged.neoforge.attachment;

import java.io.IOException;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** The recipient is the server-side player. Initial writes must include the full value. */
public interface AttachmentSyncHandler<T> {
    default boolean sendToPlayer(IAttachmentHolder holder, IAttachmentHolder player) { return true; }
    void write(RegistryFriendlyByteBuf buffer, T value, boolean initialSync) throws IOException;
    T read(IAttachmentHolder holder, RegistryFriendlyByteBuf buffer, T previousValue) throws IOException;
}

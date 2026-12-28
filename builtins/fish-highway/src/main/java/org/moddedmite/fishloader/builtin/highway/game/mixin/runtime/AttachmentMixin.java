package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.neoforged.neoforge.attachment.AttachmentType;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage;
import org.spongepowered.asm.mixin.*;

@Mixin({World.class, Chunk.class, Entity.class, TileEntity.class})
public abstract class AttachmentMixin implements AttachmentStorage.Access {
    @Unique private AttachmentStorage highway$storage;

    public AttachmentStorage highway$attachments(boolean create) {
        if (highway$storage == null && (create || (Object)this instanceof WorldServer)) {
            highway$storage = new AttachmentStorage(this);
            if ((Object)this instanceof WorldServer world) AttachmentStorage.LevelData.bind(world);
        }
        return highway$storage;
    }

    public void syncData(AttachmentType<?> type) {
        org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentNetwork.update(this, type);
    }

    public boolean hasAttachments() {
        var storage = highway$attachments(false);
        return storage != null && storage.hasAttachments();
    }

    public boolean hasData(AttachmentType<?> type) { return getExistingDataOrNull(type) != null; }
    public <T> T getExistingDataOrNull(AttachmentType<T> type) {
        var storage = highway$attachments(false);
        return storage == null ? null : storage.getExistingDataOrNull(type);
    }
    public <T> T removeData(AttachmentType<T> type) {
        var storage = highway$attachments(false);
        return storage == null ? null : storage.removeData(type);
    }
}

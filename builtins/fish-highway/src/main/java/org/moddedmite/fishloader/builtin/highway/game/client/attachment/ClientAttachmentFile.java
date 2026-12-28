package org.moddedmite.fishloader.builtin.highway.game.client.attachment;

import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTTagCompound;

/** Connection-local data, isolated by server address or integrated save name. */
public final class ClientAttachmentFile {
    private final AttachmentStorage.Session session = new AttachmentStorage.Session(null);
    private Path path;
    private boolean opened;

    public void bind(Path directory, String key) {
        var id = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        path = directory.resolve("fish/client_session_attachments").resolve(id + ".dat");
    }

    public AttachmentStorage.Session get() {
        if (!opened && path != null) {
            opened = true;
            if (Files.exists(path)) {
                try (var in = Files.newInputStream(path)) {
                    AttachmentStorage.load(session, CompressedStreamTools.readCompressed(in));
                } catch (IOException | RuntimeException ex) {
                    path = null;
                    System.getLogger("FishLoader").log(System.Logger.Level.WARNING, "Reading client attachments", ex);
                }
            }
        }
        return session;
    }

    public void close() {
        if (!opened || path == null) return;
        Path file = path;
        path = null;
        try {
            var root = new NBTTagCompound();
            AttachmentStorage.save(session, root);
            if (root.hasNoTags()) {
                Files.deleteIfExists(file);
                return;
            }
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "session-", ".tmp");
            try {
                try (var out = Files.newOutputStream(temp)) {
                    CompressedStreamTools.writeCompressed(root, out);
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | RuntimeException ex) {
            System.getLogger("FishLoader").log(System.Logger.Level.WARNING, "Saving client attachments", ex);
        }
    }
}

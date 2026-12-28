package org.moddedmite.fishloader.builtin.highway.game.attachment;

import org.moddedmite.fishloader.builtin.highway.game.registry.RegistrationDiagnostics;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.Packet;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.AttachmentDiagnostics;

public final class AttachmentReport {
    private record Entry(String mod, boolean persistent, boolean synced, boolean copyOnDeath) {}
    private final Map<String, Entry> types = new TreeMap<>();

    public static void install() {
        var report = new AttachmentReport();
        var registry = NeoForgeRegistries.ATTACHMENT_TYPES;
        var owners = RegistrationDiagnostics.owners(registry);
        for (var id : registry.keySet()) {
            var type = registry.getValueOrThrow(id);
            report.types.put(id.toString(), new Entry(owners.getOrDefault(id.toString(), "unknown"),
                    type.serializer() != null, type.syncHandler() != null, type.copiesOnDeath()));
        }
        AttachmentDiagnostics.of(Packet.class).bind(report::query);
    }

    private List<String> query(String action, Object target) throws IOException {
        if (action.equals("dump")) {
            var dir = Files.createDirectories(Path.of("debug/attachments"));
            var file = dir.resolve("index.json");
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(types));
            return List.of("Attachment types: " + file);
        }
        if (action.equals("list")) {
            if (types.isEmpty()) return List.of("No attachment types registered");
            return types.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList();
        }
        if (!action.equals("inspect") || !(target instanceof AttachmentStorage.Access access))
            throw new IllegalArgumentException("Missing attachment holder");
        var storage = access.highway$attachments(false);
        var rows = new TreeMap<String, String>();
        if (storage != null) storage.inspect(rows);
        if (rows.isEmpty()) return List.of("No attachments");
        return rows.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList();
    }
}

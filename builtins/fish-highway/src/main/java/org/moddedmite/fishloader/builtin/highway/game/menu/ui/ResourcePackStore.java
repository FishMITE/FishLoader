package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.ResourcePackRepository;
import net.minecraft.ResourcePackRepositoryEntry;
import net.minecraft.server.packs.repository.PackRepository;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackRepository;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Persists ordered multi-pack selections to {@code config/fish-resourcepacks.json}
 * relative to the instance's game directory, stored from lowest to highest priority
 * (matching {@link ResourcePackRepository#getRepositoryEntries()}).
 */
public final class ResourcePackStore {
    private static final String FILE_NAME = "fish-resourcepacks.json";

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    private ResourcePackStore() {}

    public static File configFile(ResourcePackRepository repository) {
        File packDir = repository.getDirResourcepacks();
        File gameDir = packDir != null && packDir.getParentFile() != null ? packDir.getParentFile() : new File(".");
        return new File(new File(gameDir, "config"), FILE_NAME);
    }

    static List<String> read(Path file) throws IOException {
        try (var reader = new JsonReader(Files.newBufferedReader(file))) {
            reader.setStrictness(Strictness.STRICT);
            List<String> selected = null;
            if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                // Legacy configs stored the list directly.
                selected = readNames(reader);
            } else if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                reader.beginObject();
                while (reader.hasNext()) {
                    if (!reader.nextName().equals("selected")) {
                        reader.skipValue();
                        continue;
                    }
                    if (selected != null) throw new IOException("Duplicate selected list");
                    selected = readNames(reader);
                }
                reader.endObject();
            }
            if (selected == null || reader.peek() != JsonToken.END_DOCUMENT)
                throw new IOException("Invalid resource pack selection");
            return selected;
        }
    }

    private static List<String> readNames(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) throw new IOException("Expected a resource pack list");
        reader.beginArray();
        var names = new ArrayList<String>();
        while (reader.hasNext()) {
            if (reader.peek() != JsonToken.STRING) throw new IOException("Expected a resource pack name");
            var name = reader.nextString();
            if (name.isEmpty()) throw new IOException("Empty resource pack name");
            names.add(name);
        }
        reader.endArray();
        return names;
    }

    static void write(Path file, List<String> names) throws IOException {
        var directory = Files.createDirectories(file.toAbsolutePath().getParent());
        var tmp = Files.createTempFile(directory, ".fish-resourcepacks-", ".tmp");
        try {
            Files.writeString(tmp, JSON.toJson(Map.of("selected", names)) + "\n");
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    public static PackRepository selection(ResourcePackRepository repository) {
        var packs = ((ClientPackRepository) repository).fishloader$createPackRepository();
        packs.reload();
        List<String> ids = new ArrayList<>();
        for (var entry : repository.getRepositoryEntries())
            ids.add("file/" + ((ResourcePackRepositoryEntry) entry).getResourcePackName());
        packs.setSelected(ids);
        return packs;
    }

    static Map<String, ResourcePackRepositoryEntry> entries(ResourcePackRepository repository) {
        var result = new LinkedHashMap<String, ResourcePackRepositoryEntry>();
        for (var obj : repository.getRepositoryEntriesAll()) {
            var entry = (ResourcePackRepositoryEntry) obj;
            result.put("file/" + entry.getResourcePackName(), entry);
        }
        return result;
    }

    private static ResourcePackRepositoryEntry[] resolve(ResourcePackRepository repository, PackRepository packs) {
        var entries = entries(repository);
        return packs.getSelectedIds().stream().filter(id -> id.startsWith("file/")).map(entries::get)
                .map(java.util.Objects::requireNonNull).toArray(ResourcePackRepositoryEntry[]::new);
    }

    public static void restore(ResourcePackRepository repository) {
        var packs = selection(repository);
        Path file = configFile(repository).toPath();
        if (Files.exists(file)) {
            try {
                packs.setSelected(read(file).stream().map(name -> "file/" + name).toList());
            } catch (IOException | IllegalStateException ex) {
                System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Keeping current resource packs, cannot read " + file, ex);
            }
        }
        repository.setRepositoryEntries(resolve(repository, packs));
    }

    // R196 compares both old and new entries against the current file timestamp. Even when
    // the IDs are unchanged a replaced ZIP can still have an open handle to the old file.
    @SuppressWarnings("unchecked")
    public static void apply(ResourcePackRepository repository, PackRepository packs, Runnable refresh) throws IOException {
        var next = resolve(repository, packs);
        List<ResourcePackRepositoryEntry> previous = List.copyOf(repository.getRepositoryEntries());
        var names = java.util.Arrays.stream(next).map(ResourcePackRepositoryEntry::getResourcePackName).toList();
        var file = configFile(repository).toPath();
        boolean unchanged = names.equals(previous.stream().map(ResourcePackRepositoryEntry::getResourcePackName).toList());
        if (unchanged && names.isEmpty()) return;
        for (var entry : previous) entry.closeResourcePack();
        repository.setRepositoryEntries(next);
        try {
            refresh.run();
            if (!unchanged) write(file, names);
        } catch (IOException | RuntimeException failure) {
            for (var entry : next) entry.closeResourcePack();
            repository.setRepositoryEntries(previous.toArray(ResourcePackRepositoryEntry[]::new));
            try {
                refresh.run();
            } catch (RuntimeException rollback) {
                if (rollback != failure) failure.addSuppressed(rollback);
            }
            throw failure;
        }
    }
}

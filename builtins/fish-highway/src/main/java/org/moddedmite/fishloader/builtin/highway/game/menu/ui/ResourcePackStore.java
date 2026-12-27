package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.minecraft.ResourcePackRepository;
import net.minecraft.ResourcePackRepositoryEntry;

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

    public static boolean isBuiltinMitePack(String name) {
        if (name == null) return false;
        return name.equalsIgnoreCase("MITE Resource Pack 1.6.4.zip")
                || name.equalsIgnoreCase("MITE Resource Pack 1.6.4");
    }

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

    @SuppressWarnings("unchecked")
    public static void restore(ResourcePackRepository repository) {
        Path file = configFile(repository).toPath();
        if (Files.notExists(file)) {
            // First run without multi-pack config: filter out MITE's auto-loaded pack if vanilla selected it.
            List<ResourcePackRepositoryEntry> existing = repository.getRepositoryEntries();
            List<ResourcePackRepositoryEntry> cleaned = new ArrayList<>();
            for (ResourcePackRepositoryEntry entry : existing) {
                if (!isBuiltinMitePack(entry.getResourcePackName())) {
                    cleaned.add(entry);
                }
            }
            if (cleaned.size() != existing.size()) {
                repository.setRepositoryEntries(cleaned.toArray(new ResourcePackRepositoryEntry[0]));
            }
            return;
        }

        List<String> saved;
        try {
            saved = read(file);
        } catch (IOException | IllegalStateException ex) {
            System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Keeping current resource packs, cannot read " + file, ex);
            return;
        }

        Map<String, ResourcePackRepositoryEntry> availableByName = new LinkedHashMap<>();
        for (Object obj : repository.getRepositoryEntriesAll()) {
            if (obj instanceof ResourcePackRepositoryEntry entry) {
                if (!isBuiltinMitePack(entry.getResourcePackName())) {
                    availableByName.put(entry.getResourcePackName(), entry);
                }
            }
        }

        List<ResourcePackRepositoryEntry> resolved = new ArrayList<>();
        for (String name : saved) {
            ResourcePackRepositoryEntry entry = availableByName.remove(name);
            if (entry != null) {
                resolved.add(entry);
            }
        }
        repository.setRepositoryEntries(resolved.toArray(new ResourcePackRepositoryEntry[0]));
    }
}

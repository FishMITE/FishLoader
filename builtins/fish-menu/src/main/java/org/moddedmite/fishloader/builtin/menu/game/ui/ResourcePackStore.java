package org.moddedmite.fishloader.builtin.menu.game.ui;

import net.minecraft.ResourcePackRepository;
import net.minecraft.ResourcePackRepositoryEntry;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

    public static List<String> load(ResourcePackRepository repository) {
        File file = configFile(repository);
        if (!file.isFile()) return null;
        try {
            String raw = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            return parseSelectedArray(raw);
        } catch (IOException ignored) {
            return null;
        }
    }

    public static void save(ResourcePackRepository repository, List<ResourcePackRepositoryEntry> orderedLowToHigh) {
        File file = configFile(repository);
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) {
            parent.mkdirs();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"selected\": [");
        for (int i = 0; i < orderedLowToHigh.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append("\n    \"").append(escapeJson(orderedLowToHigh.get(i).getResourcePackName())).append('"');
        }
        if (!orderedLowToHigh.isEmpty()) {
            sb.append("\n  ");
        }
        sb.append("]\n}\n");
        try {
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) { }
    }

    @SuppressWarnings("unchecked")
    public static void restore(ResourcePackRepository repository) {
        List<String> saved = load(repository);
        if (saved == null) {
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

    private static List<String> parseSelectedArray(String json) {
        int keyIdx = json.indexOf("\"selected\"");
        int start = keyIdx >= 0 ? json.indexOf('[', keyIdx) : json.indexOf('[');
        if (start < 0) return List.of();
        List<String> result = new ArrayList<>();
        int i = start + 1;
        int len = json.length();
        while (i < len) {
            char c = json.charAt(i);
            if (c == ']') break;
            if (c == '"') {
                StringBuilder item = new StringBuilder();
                i++;
                while (i < len) {
                    char ch = json.charAt(i++);
                    if (ch == '"') break;
                    if (ch == '\\' && i < len) {
                        char esc = json.charAt(i++);
                        switch (esc) {
                            case '"', '\\', '/' -> item.append(esc);
                            case 'n' -> item.append('\n');
                            case 'r' -> item.append('\r');
                            case 't' -> item.append('\t');
                            case 'b' -> item.append('\b');
                            case 'f' -> item.append('\f');
                            case 'u' -> {
                                if (i + 4 <= len) {
                                    try {
                                        item.append((char) Integer.parseInt(json.substring(i, i + 4), 16));
                                        i += 4;
                                    } catch (NumberFormatException ignored) { }
                                }
                            }
                            default -> item.append(esc);
                        }
                    } else {
                        item.append(ch);
                    }
                }
                result.add(item.toString());
            } else {
                i++;
            }
        }
        return result;
    }

    private static String escapeJson(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}

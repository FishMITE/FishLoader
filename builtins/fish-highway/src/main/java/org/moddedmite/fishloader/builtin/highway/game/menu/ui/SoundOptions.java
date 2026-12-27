package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GameSettings;
import net.minecraft.Minecraft;
import org.lwjglx.openal.AL;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Modern Minecraft 26.1 sound category volumes and OpenAL output device preference,
 * persisted to {@code config/fish-sound.json} under the instance game directory.
 */
public final class SoundOptions {
    private static final String FILE_NAME = "fish-sound.json";

    public enum Category {
        MASTER("master", "Master Volume"),
        MUSIC("music", "Music"),
        RECORDS("records", "Jukebox/Note Blocks"),
        WEATHER("weather", "Weather"),
        BLOCKS("blocks", "Blocks"),
        HOSTILE("hostile", "Hostile Creatures"),
        NEUTRAL("neutral", "Friendly Creatures"),
        PLAYERS("players", "Players"),
        AMBIENT("ambient", "Ambient/Environment"),
        VOICE("voice", "Voice/UI");

        public final String id;
        public final String fallbackLabel;

        Category(String id, String fallbackLabel) {
            this.id = id;
            this.fallbackLabel = fallbackLabel;
        }

        public String langKey() {
            return "fish.sound.category." + id;
        }
    }

    private static final EnumMap<Category, Float> volumes = new EnumMap<>(Category.class);
    private static String preferredDevice = "";
    private static boolean loaded;

    static {
        for (Category c : Category.values()) {
            volumes.put(c, 1.0F);
        }
    }

    private SoundOptions() {}

    public static synchronized void ensureLoaded(GameSettings settings) {
        if (loaded) return;
        loaded = true;
        File file = configFile();
        if (file.isFile()) {
            try {
                parseJson(Files.readString(file.toPath(), StandardCharsets.UTF_8));
            } catch (IOException ignored) { }
        } else if (settings != null) {
            // Seed from existing 1.6.4 settings on first upgrade.
            volumes.put(Category.MASTER, clamp(settings.soundVolume));
            volumes.put(Category.MUSIC, clamp(settings.musicVolume));
        }
        AL.setPreferredDevice(preferredDevice);
        syncGameSettings(settings);
    }

    public static synchronized float get(Category category) {
        return volumes.getOrDefault(category, 1.0F);
    }

    public static synchronized void set(Category category, float value, GameSettings settings) {
        volumes.put(category, clamp(value));
        syncGameSettings(settings);
    }

    /** Effective multiplier for music or records (0..1). */
    public static synchronized float effective(Category category) {
        if (category == Category.MASTER) return get(Category.MASTER);
        return get(Category.MASTER) * get(category);
    }

    /**
     * Multiplier applied on top of vanilla SoundManager's soundVolume scaling.
     * Because vanilla already multiplies sound effects by {@code options.soundVolume}
     * (kept synced to MASTER), returning {@code get(category)} yields {@code MASTER * category}.
     */
    public static synchronized float categoryFactor(Category category) {
        if (category == Category.MASTER) return 1.0F;
        return get(category);
    }

    public static synchronized String getPreferredDevice() {
        return preferredDevice;
    }

    public static synchronized boolean setPreferredDevice(String deviceName) {
        preferredDevice = deviceName == null ? "" : deviceName;
        return AL.switchOutputDevice(preferredDevice);
    }

    public static synchronized void syncGameSettings(GameSettings settings) {
        if (settings == null) return;
        float master = get(Category.MASTER);
        settings.soundVolume = master;
        settings.musicVolume = master * get(Category.MUSIC);
    }

    public static synchronized void save(GameSettings settings) {
        syncGameSettings(settings);
        File file = configFile();
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) {
            parent.mkdirs();
        }
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"device\": \"").append(escapeJson(preferredDevice)).append("\",\n");
        sb.append("  \"volumes\": {\n");
        Category[] all = Category.values();
        for (int i = 0; i < all.length; i++) {
            Category c = all[i];
            sb.append("    \"").append(c.id).append("\": ")
                    .append(String.format(Locale.ROOT, "%.3f", get(c)));
            if (i < all.length - 1) sb.append(',');
            sb.append('\n');
        }
        sb.append("  }\n}\n");
        try {
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) { }
    }

    public static Category classify(String soundName) {
        if (soundName == null || soundName.isEmpty()) return Category.BLOCKS;
        String s = soundName.toLowerCase(Locale.ROOT);
        int colon = s.indexOf(':');
        if (colon >= 0 && colon + 1 < s.length()) {
            s = s.substring(colon + 1);
        }

        if (s.startsWith("note.") || s.startsWith("records.") || s.startsWith("streaming")) {
            return Category.RECORDS;
        }
        if (s.startsWith("ambient.weather.") || s.contains("thunder") || s.contains("rain")) {
            return Category.WEATHER;
        }
        if (s.startsWith("ambient.") || s.startsWith("portal.") || s.startsWith("minecart.")) {
            return Category.AMBIENT;
        }
        if (s.startsWith("dig.") || s.startsWith("step.") || s.startsWith("tile.")
                || s.startsWith("fire.") || s.startsWith("liquid.")
                || s.startsWith("random.door") || s.startsWith("random.chest")
                || s.startsWith("random.anvil") || s.startsWith("random.wood_click")
                || s.startsWith("random.fizz") || s.startsWith("random.fuse")
                || s.startsWith("random.explode") || s.startsWith("random.glass")) {
            return Category.BLOCKS;
        }
        if (s.startsWith("damage.") || s.startsWith("random.eat") || s.startsWith("random.drink")
                || s.startsWith("random.burp") || s.startsWith("random.bow")
                || s.startsWith("random.levelup") || s.startsWith("random.orb")
                || s.startsWith("random.pop") || s.startsWith("random.break")
                || s.startsWith("random.splash") || s.startsWith("random.swim")
                || s.startsWith("random.breath") || s.startsWith("random.classic_hurt")) {
            return Category.PLAYERS;
        }
        if (s.equals("random.click") || s.startsWith("gui.") || s.startsWith("ui.")) {
            return Category.VOICE;
        }
        if (s.startsWith("mob.")) {
            return isFriendlyMob(s) ? Category.NEUTRAL : Category.HOSTILE;
        }
        return Category.BLOCKS;
    }

    private static boolean isFriendlyMob(String s) {
        return s.startsWith("mob.cow")
                || s.startsWith("mob.pig")
                || s.startsWith("mob.sheep")
                || s.startsWith("mob.chicken")
                || s.startsWith("mob.wolf")
                || s.startsWith("mob.cat")
                || s.startsWith("mob.horse")
                || s.startsWith("mob.villager")
                || s.startsWith("mob.bat")
                || s.startsWith("mob.irongolem")
                || s.startsWith("mob.ocelot")
                || s.startsWith("mob.squid")
                || s.startsWith("mob.snowman");
    }

    private static File configFile() {
        Minecraft mc = Minecraft.getMinecraft();
        File gameDir = (mc != null && mc.mcDataDir != null) ? mc.mcDataDir : new File(".");
        return new File(new File(gameDir, "config"), FILE_NAME);
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static void parseJson(String json) {
        String dev = extractString(json, "\"device\"");
        if (dev != null) preferredDevice = dev;
        for (Category c : Category.values()) {
            Float val = extractFloat(json, "\"" + c.id + "\"");
            if (val != null) {
                volumes.put(c, clamp(val));
            }
        }
    }

    private static String extractString(String json, String key) {
        int idx = json.indexOf(key);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + key.length());
        if (colon < 0) return null;
        int start = json.indexOf('"', colon + 1);
        if (start < 0) return null;
        StringBuilder out = new StringBuilder();
        int i = start + 1;
        while (i < json.length()) {
            char ch = json.charAt(i++);
            if (ch == '"') return out.toString();
            if (ch == '\\' && i < json.length()) {
                char esc = json.charAt(i++);
                switch (esc) {
                    case '"', '\\', '/' -> out.append(esc);
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    default -> out.append(esc);
                }
            } else {
                out.append(ch);
            }
        }
        return null;
    }

    private static Float extractFloat(String json, String key) {
        int idx = json.indexOf(key);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + key.length());
        if (colon < 0) return null;
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        int start = i;
        while (i < json.length()) {
            char c = json.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.' || c == '-' || c == '+') {
                i++;
            } else {
                break;
            }
        }
        if (i == start) return null;
        try {
            return Float.parseFloat(json.substring(start, i));
        } catch (NumberFormatException ignored) {
            return null;
        }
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
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}

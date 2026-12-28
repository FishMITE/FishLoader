package net.xiaoyu233.fml.config;

import com.google.gson.JsonElement;
import java.util.*;
import java.util.function.*;

/** Client extensions register once during startup. Each screen owns its own unsaved drafts. */
public final class VideoSettingsRegistry {
    private static final Map<String, Supplier<? extends Panel>> factories = new LinkedHashMap<>();

    private VideoSettingsRegistry() {}

    public static synchronized void register(String id, Supplier<? extends Panel> factory) {
        if (id.isBlank() || factories.putIfAbsent(id, Objects.requireNonNull(factory)) != null)
            throw new IllegalArgumentException("Invalid or duplicate video panel: " + id);
    }

    public static synchronized List<Panel> open() {
        return factories.values().stream().<Panel>map(Supplier::get).toList();
    }

    public enum Preset { COMPATIBLE, BALANCED, PERFORMANCE }

    public interface Panel {
        default void display(Controls ui) {}
        default void engine(Controls ui, boolean vulkan) {}
        default void sections(Controls ui, boolean vulkan) {}
        default void diagnostics(BiConsumer<String, Supplier<String>> rows) {}
        default void preset(Preset preset) {}
        default boolean matches(Preset preset) { return true; }
        default boolean restartRequired() { return false; }
        boolean changed();
        void reset();
        void collect(Edits edits);
    }

    /** Labels and tips are localized by the provider. Actions receive true for Shift-click. */
    public interface Controls {
        String translate(String key);
        void section(String title);
        void button(String label, String tip, boolean wide, boolean enabled, Consumer<Boolean> action);
        void slider(Supplier<String> label, String tip, int steps, IntSupplier index, IntConsumer select);
        default void toggle(String name, String tip, boolean value, boolean enabled, Consumer<Boolean> select) {
            button(name + ": " + translate(value ? "options.on" : "options.off"), tip,
                    false, enabled, reverse -> select.accept(!value));
        }
        default void choice(String name, String tip, List<String> values, int index, IntConsumer select) {
            button(name + ": " + values.get(index), tip, false, true,
                    reverse -> select.accept(Math.floorMod(index + (reverse ? -1 : 1), values.size())));
        }
    }

    /** Accumulate all extensions into a single validated config write. */
    public static final class Edits {
        private final Map<ConfigValue<?>, JsonElement> values = new LinkedHashMap<>();

        public <T> void set(ConfigValue<T> key, T value) {
            if (Objects.equals(key.savedValue(), value)) return;
            if (values.putIfAbsent(key, key.entry.getCodec().write(value)) != null)
                throw new IllegalArgumentException("Duplicate video setting: " + key.entry.getName());
        }

        public void save(ModConfig config) throws java.io.IOException {
            if (!values.isEmpty()) config.applyAt(config.path(), values, true);
        }
    }
}

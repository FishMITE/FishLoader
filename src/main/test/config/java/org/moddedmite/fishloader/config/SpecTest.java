package org.moddedmite.fishloader.config;

import java.nio.file.*;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SpecTest {
    @Test void oversizedSyncPreservesFile(@TempDir Path dir) throws Exception {
        var builder = new ModConfigSpec.Builder();
        var label = builder.define("label", "old");
        var spec = builder.build();
        var file = dir.resolve("limits.json");
        spec.bind(file, true, () -> {});
        spec.limitSync(() -> 128);
        spec.load(file);
        var original = Files.readString(file);
        label.set("x".repeat(256));
        assertThrows(IllegalArgumentException.class, spec::save);
        assertEquals("old", label.get());
        assertEquals(original, Files.readString(file));
        spec.unload();
    }

    @Test void editorSession(@TempDir Path dir) {
        var builder = new ModConfigSpec.Builder();
        var cost = builder.define("cost", 2);
        var spec = builder.build();
        var file = dir.resolve("machine.json");
        var callbacks = new java.util.concurrent.atomic.AtomicInteger();
        spec.bind(file, true, callbacks::incrementAndGet);
        spec.load(file);
        var view = org.moddedmite.fishloader.config.ConfigAccess.files().stream()
                .filter(v -> v.getPathToConfigFile().equals(file.toFile())).findFirst().orElseThrow();
        var entry = (net.xiaoyu233.fml.config.ConfigEntry<?>) view.getRoot().getChild().getFirst();
        var edit = org.moddedmite.fishloader.config.ConfigAccess.submit(view, java.util.Map.of(entry, new com.google.gson.JsonPrimitive(3)));
        org.moddedmite.fishloader.config.ConfigAccess.tick(false);
        assertFalse(edit.isDone());
        org.moddedmite.fishloader.config.ConfigAccess.tick(true);
        assertFalse(edit.join());
        assertEquals(3, cost.get());
        var stale = org.moddedmite.fishloader.config.ConfigAccess.submit(view, java.util.Map.of(entry, new com.google.gson.JsonPrimitive(4)));
        spec.unload();
        spec.load(file);
        org.moddedmite.fishloader.config.ConfigAccess.tick(true);
        assertTrue(stale.isCompletedExceptionally());
        assertEquals(3, cost.get());
        assertEquals(1, callbacks.get());
        spec.unload();
    }

    @Test void stagedEditsAndRestart(@TempDir Path dir) throws Exception {
        var builder = new ModConfigSpec.Builder();
        var cost = builder.defineInRange("machine.cost", 2, 1, 64);
        var ticks = builder.worldRestart().define("ticks", 80);
        var spec = builder.build();
        var path = dir.resolve("old.json");
        Files.writeString(path, "{\"extra\":42}");
        spec.load(path);
        cost.set(3);
        ticks.set(100);
        assertEquals(2, cost.get());
        spec.save();
        assertTrue(Files.readString(path).contains("extra"));
        assertEquals(3, cost.get());
        assertEquals(80, ticks.get());
        spec.worldStarted();
        assertEquals(100, ticks.get());
        Files.writeString(path, "{\"ticks\":false}");
        assertThrows(IllegalArgumentException.class, spec::reload);
        assertEquals(3, cost.get());
        spec.unload();
        assertThrows(IllegalStateException.class, cost::get);
    }
}

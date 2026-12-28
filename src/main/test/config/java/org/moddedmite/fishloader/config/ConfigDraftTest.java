package org.moddedmite.fishloader.config;

import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.RestartType;
import net.xiaoyu233.fml.config.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

@SuppressWarnings("deprecation")
class ConfigDraftTest {
    enum Mode { NORMAL, QUICK }

    @Test void specEditing(@TempDir Path dir) throws Exception {
        var builder = new ModConfigSpec.Builder().push("machine");
        var time = builder.worldRestart().translation("machine.time").defineInRange("time", 80, 1, 100);
        var mode = builder.gameRestart().defineEnum("mode", Mode.NORMAL);
        var items = builder.defineListAllowEmpty("items", List.<String>of(), () -> "a", x -> !x.equals("bad"));
        var number = builder.define("number", 9007199254740992L);
        var spec = builder.pop().build();
        var file = dir.resolve("draft.json");
        var calls = new AtomicInteger();
        spec.bind(file, false, calls::incrementAndGet);
        spec.load(file);
        try {
            var registry = ConfigAccess.clientFile(spec).orElseThrow();
            var draft = new ConfigDraft(registry, spec);
            var ticks = draft.items().getFirst();
            assertEquals("machine.time", ticks.translation);
            assertEquals("1 .. 100", ticks.range);
            assertThrows(IllegalArgumentException.class, () -> draft.set(ticks, ticks.parse("0")));
            draft.set(ticks, ticks.parse("07"));
            assertEquals(RestartType.WORLD, draft.restart());
            assertEquals(80, time.getRaw());
            draft.resetAll();
            assertFalse(draft.dirty());
            draft.undo();
            var list = draft.items().get(2);
            var values = draft.value(list).getAsJsonArray();
            values.add(list.parseElement("bad", null));
            assertThrows(IllegalArgumentException.class, () -> draft.set(list, values));
            values.set(0, list.parseElement("123", null));
            draft.set(list, values);
            draft.set(draft.items().get(1), new JsonPrimitive("QUICK"));
            var big = draft.items().getLast();
            draft.set(big, big.parse("9007199254740993"));
            assertEquals(0, calls.get());
            assertEquals(RestartType.GAME, draft.save());
            assertFalse(draft.dirty());
            assertFalse(draft.canUndo());
            assertEquals(RestartType.GAME, draft.restart());
            assertEquals(List.of("123"), items.get());
            assertEquals(9007199254740993L, number.get());
            assertEquals(1, calls.get());
            assertEquals(80, time.get());
            assertEquals(Mode.NORMAL, mode.get());
            assertEquals(Mode.QUICK, mode.getRaw());
            spec.worldStarted();
            assertEquals(7, time.get());
            var stale = new ConfigDraft(registry, spec);
            stale.set(stale.items().getFirst(), new JsonPrimitive(9));
            spec.unload();
            assertThrows(IllegalStateException.class, stale::save);
        } finally {
            if (spec.isLoaded()) spec.unload();
        }
    }

    @Test void legacyFailureKeepsDraft() throws Exception {
        var config = ModConfig.create("draft/legacy.json", 1);
        var value = config.define("root.value", 2, ValueCodec.intRange(1, 10)).requiresRestart();
        var registry = new ConfigRegistry(config.editorRoot(), new java.io.File("draft/legacy.json"));
        Files.createDirectories(config.path().getParent());
        Files.writeString(config.path(), "{\"root\":{\"value\":2},\"extra\":1}");
        assertTrue(registry.load().successful());
        var draft = new ConfigDraft(registry, null);
        var item = draft.items().getFirst();
        assertThrows(IllegalArgumentException.class, () -> draft.set(item, item.parse("11")));
        draft.set(item, item.parse("3"));
        var original = Files.readString(config.path());
        Files.writeString(config.path(), "{\"config_version\":9}");
        assertThrows(IOException.class, draft::save);
        assertEquals(2, value.savedValue());
        assertTrue(draft.dirty());
        Files.writeString(config.path(), original);
        assertEquals(RestartType.GAME, draft.save());
        assertEquals(2, value.get());
        assertEquals(3, value.savedValue());
        assertTrue(Files.readString(config.path()).contains("extra"));
    }
}

package net.minecraft.data;

import java.nio.file.*;
import com.mojang.serialization.JsonOps;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Display;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Frame;
import java.util.*;
import net.minecraft.data.advancements.AdvancementProvider;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.data.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Criterion;
import org.moddedmite.fishloader.builtin.highway.api.SoundDefinition;
import org.moddedmite.fishloader.builtin.highway.api.SoundDefinition.Sound;
import static org.junit.jupiter.api.Assertions.*;

class AdvancementSoundTest {
    @TempDir Path root;
    private final Identifier id = Identifier.parse("test:tap");

    private AdvancementDefinition entry(Optional<Identifier> parent) {
        return new AdvancementDefinition(parent, "title", "description",
                Map.of("a", Criterion.inventory(id), "b", Criterion.crafted(id), "c", Criterion.inventory(id)),
                List.of(List.of("a","b"), List.of("c")), List.of(id));
    }

    @Test void requirementsAndParentGraph() {
        var goal = entry(Optional.empty());
        assertTrue(goal.complete(Set.of("b","c")));
        assertFalse(goal.complete(Set.of("a","b")));
        assertThrows(IllegalArgumentException.class, () -> new AdvancementDefinition(Optional.empty(), "title",
                "description", goal.criteria(), List.of(List.of("typo")), List.of()));
        var child = entry(Optional.of(id));
        assertThrows(IllegalArgumentException.class, () -> AdvancementDefinition.validate(Map.of(id, child)));
        assertThrows(IllegalArgumentException.class, () -> AdvancementDefinition.validate(Map.of(Identifier.parse("other"), child)));
    }

    @Test void displayDefaultsAndRoundTrip() {
        var def = entry(Optional.empty());
        var codec = AdvancementDefinition.CODEC;
        var json = codec.encodeStart(JsonOps.INSTANCE, def).getOrThrow();
        assertEquals(Set.of("title", "description"), json.getAsJsonObject().getAsJsonObject("display").keySet());
        var legacy = codec.parse(JsonOps.INSTANCE, json).getOrThrow().display();
        assertTrue(legacy.showToast() && legacy.announceToChat() && !legacy.hidden());
        assertEquals(Frame.TASK, legacy.frame());
        for (var frame : Frame.values()) {
            var display = new Display("Root", "Description", Optional.of(id), Optional.of(id), frame, false, false, true);
            var custom = new AdvancementDefinition(Optional.empty(), display, def.criteria(), def.requirements(), List.of());
            var encoded = codec.encodeStart(JsonOps.INSTANCE, custom).getOrThrow();
            assertEquals(custom, codec.parse(JsonOps.INSTANCE, encoded).getOrThrow());
            assertThrows(IllegalArgumentException.class, () -> new AdvancementDefinition(Optional.of(id), display,
                    def.criteria(), def.requirements(), List.of()));
        }
        for (String path : List.of("test:../secret", "test:textures/a.png", "test:gui//a"))
            assertThrows(IllegalArgumentException.class, () -> new Display("A", "B", Optional.empty(),
                    Optional.of(Identifier.parse(path)), Frame.TASK, true, true, false));
    }

    @Test void checkBackgroundTexture() throws Exception {
        var gen = new DataGenerator(new PackOutput(root.resolve("out")), new ExistingFileHelper(List.of(root)));
        var display = new Display("Root", "Description", Optional.empty(), Optional.of(id), Frame.TASK, true, true, false);
        var def = new AdvancementDefinition(Optional.empty(), display, Map.of("a", Criterion.inventory(id)),
                List.of(List.of("a")), List.of());
        gen.addProvider("server", new AdvancementProvider(gen.getPackOutput(), gen.getExistingFileHelper(),
                entries -> entries.accept(id, def)));
        assertTrue(assertThrows(IllegalStateException.class, () -> gen.run(false)).getMessage().contains("tap.png"));
        Files.createFile(Files.createDirectories(root.resolve("assets/test/textures")).resolve("tap.png"));
        gen.run(false);
        gen.run(true);
    }

    @Test void missingRecipeIsTransactional() {
        var gen = new DataGenerator(new PackOutput(root.resolve("out")));
        gen.addProvider("server", new AdvancementProvider(gen.getPackOutput(), gen.getExistingFileHelper(),
                entries -> entries.accept(id, entry(Optional.empty()))));
        assertTrue(assertThrows(IllegalStateException.class, () -> gen.run(false)).getMessage().contains("tap.json"));
        assertFalse(Files.exists(root.resolve("out/data/test/advancement/tap.json")));
    }

    @Test void soundsCheckFilesAndCycles() throws Exception {
        var ref = new SoundDefinition(Optional.empty(), List.of(new Sound(id,"event",1,1,1)));
        assertThrows(IllegalArgumentException.class, () -> SoundDefinition.validate(Map.of(id,ref)));
        assertThrows(IllegalArgumentException.class, () -> new Sound(id,"file",0,1,1));
        assertThrows(IllegalArgumentException.class, () -> new Sound(Identifier.parse("test:../bad"),"file",1,1,1));
        var files = new ExistingFileHelper(List.of(root));
        var gen = new DataGenerator(new PackOutput(root.resolve("out")), files);
        gen.addProvider("client", new SoundDefinitionsProvider(gen.getPackOutput(),"test",files) {
            protected void registerSounds() {
                add("tap", new SoundDefinition(Optional.empty(), List.of(new Sound(id,"file",1,1,1))));
                add("alias", ref);
            }
        });
        assertTrue(assertThrows(IllegalStateException.class, () -> gen.run(false)).getMessage().contains("tap.ogg"));
        Files.createFile(Files.createDirectories(root.resolve("assets/test/sounds")).resolve("tap.ogg"));
        gen.run(false);
        gen.run(true);
    }
}

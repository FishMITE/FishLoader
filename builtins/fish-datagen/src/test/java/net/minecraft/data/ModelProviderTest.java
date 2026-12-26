package net.minecraft.data;

import com.google.gson.JsonParser;
import java.nio.file.*;
import net.minecraft.client.data.models.*;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ModelProviderTest {
    @TempDir Path root;

    @Test void clientResourcesAndCache() throws Exception {
        var gen = new DataGenerator(new PackOutput(root.resolve("gen")),
                new net.neoforged.neoforge.common.data.ExistingFileHelper(java.util.List.of(root.resolve("base"))));
        gen.addProvider("client", new ModelProvider(gen.getPackOutput(), "test") {
            protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
                blocks.createTrivialCube(Identifier.parse("test:brick"));
                blocks.createHorizontalFacingBlock(Identifier.parse("test:machine"), Identifier.parse("test:block/front"),
                        Identifier.parse("test:block/side"), Identifier.parse("test:block/top"));
                items.generateFlatItem(Identifier.parse("test:sheet"));
            }
        });
        String errors = assertThrows(IllegalStateException.class, () -> gen.run(false)).getMessage();
        assertTrue(errors.contains("client/Models/test test:block/machine textures.front"));
        assertTrue(errors.contains("test:item/sheet textures.layer0"));
        assertFalse(Files.exists(root.resolve("gen")));
        for (String name : new String[]{"block/brick","block/front","block/side","block/top","item/sheet"}) {
            var file = root.resolve("base/assets/test/textures/" + name + ".png");
            Files.createDirectories(file.getParent());
            Files.createFile(file);
        }
        gen.run(false);
        gen.run(true);
        var assets = root.resolve("gen/assets/test");
        var state = JsonParser.parseString(Files.readString(assets.resolve("blockstates/machine.json"))).getAsJsonObject();
        var choices = state.getAsJsonObject("variants");
        assertEquals(4, choices.size());
        assertEquals(90, choices.getAsJsonObject("facing=east").get("y").getAsInt());
        assertTrue(Files.readString(assets.resolve("items/brick.json")).contains("test:block/brick"));
        assertTrue(Files.readString(assets.resolve("items/sheet.json")).contains("test:item/sheet"));
        assertTrue(Files.readString(assets.resolve("models/item/sheet.json")).contains("minecraft:item/generated"));
    }

    @Test void duplicateItemDefinition() {
        var gen = new DataGenerator(new PackOutput(root.resolve("gen")),
                new net.neoforged.neoforge.common.data.ExistingFileHelper(java.util.List.of(root.resolve("base"))));
        gen.addProvider("client", new ModelProvider(gen.getPackOutput(), "test") {
            protected void registerModels(BlockModelGenerators blocks, ItemModelGenerators items) {
                blocks.createTrivialCube(Identifier.parse("test:brick"));
                items.generateFlatItem(Identifier.parse("test:brick"));
            }
        });
        assertThrows(IllegalArgumentException.class, () -> gen.run(false));
    }
}

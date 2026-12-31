package net.minecraft.network.chat;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.ChatMessageComponent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ComponentTextTest {
    private static Path dataRoot() {
        for (Path candidate : List.of(
                Path.of("builtins/fish-highway/src/main/data"),
                Path.of("src/main/data"),
                Path.of("../../../../builtins/fish-highway/src/main/data"))) {
            if (Files.isDirectory(candidate)) return candidate;
        }
        throw new IllegalStateException("Cannot locate builtins/fish-highway/src/main/data from " + Path.of("").toAbsolutePath());
    }

    @Test
    void openInventoryDescriptionFormatsKeybind() throws IOException {
        var json = JsonParser.parseString(Files.readString(dataRoot().resolve("mite/advancement/story/open_inventory.json")))
                .getAsJsonObject();
        var description = Component.CODEC.parse(JsonOps.INSTANCE, json.getAsJsonObject("display").get("description"))
                .getOrThrow();
        assertEquals("按“E”来打开你的物品栏",
                description.getString(
                        key -> "achievement.openInventory.desc".equals(key) ? "按“%1$s”来打开你的物品栏" : key,
                        name -> "key.inventory".equals(name) ? "E" : name));
        assertEquals("Press 'I' to open your inventory.",
                description.getString(
                        key -> "achievement.openInventory.desc".equals(key) ? "Press '%1$s' to open your inventory." : key,
                        name -> "key.inventory".equals(name) ? "I" : name));
    }

    @Test
    void getStringHandlesExtraFallbackAndBadFormat() {
        var nested = Component.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {
                  "translate": "missing.key",
                  "fallback": "Fallback %1$s",
                  "with": [{"translate": "inner.key"}],
                  "extra": [{"text": " + "}, {"keybind": "key.jump"}]
                }
                """)).getOrThrow();
        assertEquals("Fallback inner + SPACE",
                nested.getString(
                        key -> Map.of("inner.key", "inner").getOrDefault(key, key),
                        key -> "key.jump".equals(key) ? "SPACE" : key));

        var badFormat = Component.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"translate": "bad.fmt", "with": ["value"]}
                """)).getOrThrow();
        assertEquals("broken %d",
                badFormat.getString(key -> "broken %d", key -> key));
    }

    @Test
    void advancementAnnouncementRoundTripsStructureAndColor() {
        for (var color : List.of(ChatFormatting.GREEN, ChatFormatting.DARK_PURPLE)) {
            var title = Component.translatable("achievement.openInventory");
            var tooltip = title.copy().withStyle(color).append("\n").append(Component.literal("desc"));
            var decorated = Component.literal("[").copy().append(title.copy().withHoverText(tooltip)).append("]").withStyle(color);
            var announcement = Component.translatable("chat.type.advancement.task", Component.literal("Player"), decorated);

            var legacy = announcement.toChatMessageComponent();
            var json = legacy.toJson();
            String expectedColor = color.name().toLowerCase(java.util.Locale.ROOT);
            assertTrue(json.contains("\"translate\":\"chat.type.advancement.task\""), json);
            assertTrue(json.contains("\"translate\":\"achievement.openInventory\""), json);
            assertTrue(json.contains("\"color\":\"" + expectedColor + "\""), json);

            var decoded = ChatMessageComponent.createFromJson(json);
            assertEquals(json, decoded.toJson());
        }
    }

    @Test
    void styledLeafLiteralPreservesColorAcrossJsonRoundTrip() {
        var styledLeaf = Component.literal("Notice").copy().withStyle(ChatFormatting.GOLD);
        var wrapped = Component.translatable("chat.type.advancement.task", Component.literal("Player"), styledLeaf);

        var json = wrapped.toChatMessageComponent().toJson();
        assertTrue(json.contains("\"color\":\"gold\""), json);
        var parsed = JsonParser.parseString(json).getAsJsonObject();
        var argJson = parsed.getAsJsonArray("using").get(1).toString();
        var decodedArg = ChatMessageComponent.createFromJson(argJson);
        assertEquals(net.minecraft.EnumChatFormatting.GOLD + "Notice", decodedArg.toStringWithFormatting(true));
        // Full message deserializes cleanly (1.6.4 collapses a 1-element text array into field text on re-serialize).
        assertNotNull(ChatMessageComponent.createFromJson(json));
    }

    @Test
    void unknownHexAndResetColorsDoNotThrow() {
        var hex = Component.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"text":"hello","color":"#123456","bold":true}
                """)).getOrThrow();
        var reset = Component.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"text":"world","color":"reset"}
                """)).getOrThrow();

        var hexLegacy = hex.toChatMessageComponent();
        var resetLegacy = reset.toChatMessageComponent();
        assertNotNull(ChatMessageComponent.createFromJson(hexLegacy.toJson()));
        assertNotNull(ChatMessageComponent.createFromJson(resetLegacy.toJson()));
        assertTrue(hexLegacy.toJson().contains("\"bold\":true"), hexLegacy.toJson());
        assertFalse(resetLegacy.toJson().contains("\"color\""), resetLegacy.toJson());
    }
}

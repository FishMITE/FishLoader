package net.minecraft.resources;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IdentifierTest {
    @Test
    void parsesQualifiedDefaultAndCustomSeparators() {
        var stone = Identifier.withDefaultNamespace("stone");
        assertEquals("minecraft:stone", stone.toString());
        assertEquals("stone", stone.toShortString());
        assertEquals("stone", stone.toShortLanguageKey());
        assertEquals(stone, Identifier.parse("stone"));
        assertEquals(stone, Identifier.parse(":stone"));
        assertEquals(stone, Identifier.parse(stone.toString()));
        var ore = Identifier.fromNamespaceAndPath("m", "ore/copper");
        assertEquals("m", ore.getNamespace());
        assertEquals("ore/copper", ore.getPath());
        assertEquals(ore, Identifier.bySeparator("m|ore/copper", '|'));
        assertEquals(ore, Identifier.tryBuild("m", "ore/copper"));
        assertEquals(ore, Identifier.tryParse("m:ore/copper"));
        assertEquals("m:ore/copper", ore.toShortString());
    }

    @Test
    void separatesInvalidInputFromThrowingFactories() {
        for (String value : List.of("Bad:ore", "m:Ore", "a/b:c", "a:b:c", "a:ore 1", "铁")) {
            assertNull(Identifier.tryParse(value));
            assertThrows(IllegalArgumentException.class, () -> Identifier.parse(value));
        }
        assertNull(Identifier.tryBySeparator("m|a|b", '|'));
        assertNull(Identifier.tryBuild("m", "a:b"));
        assertThrows(IllegalArgumentException.class, () -> Identifier.fromNamespaceAndPath("a/b", "c"));
        assertTrue(Identifier.isValidNamespace("m_1.2-3"));
        assertTrue(Identifier.isValidPath("block/ore_1.2-3"));
        assertTrue(Identifier.isAllowedInIdentifier(':'));
        assertFalse(Identifier.validPathChar(':'));
    }

    @Test
    void derivesAssetPathsAndLanguageKeysWithoutMutatingTheOriginal() {
        var ore = Identifier.parse("mite:copper_ore");
        var texture = ore.withPrefix("textures/block/").withSuffix(".png");
        assertEquals("mite:textures/block/copper_ore.png", texture.toString());
        assertEquals("mite_textures_block_copper_ore.png", texture.toDebugFileName());
        assertEquals(ore.withPath("copper"), ore.withPath(path -> path.replace("_ore", "")));
        assertThrows(IllegalArgumentException.class, () -> ore.withSuffix("!"));
        assertEquals("mite.copper_ore", ore.toShortLanguageKey());
        assertEquals("block.mite.copper_ore", ore.toLanguageKey("block"));
        assertEquals("block.mite.copper_ore.name", ore.toLanguageKey("block", "name"));
        assertEquals("mite:copper_ore", ore.toString());
    }

    @Test
    void comparesPathBeforeNamespaceAndUsesBothForEquality() {
        var key = Identifier.parse("z:a");
        var values = new HashMap<Identifier, String>();
        values.put(key, "found");
        assertEquals("found", values.get(Identifier.fromNamespaceAndPath("z", "a")));
        assertNull(values.get(Identifier.parse("a:a")));
        assertTrue(key.compareTo(Identifier.parse("a:b")) < 0);
        assertTrue(key.compareTo(Identifier.parse("a:a")) > 0);
        assertEquals(0, key.compareTo(Identifier.parse("z:a")));
    }
}

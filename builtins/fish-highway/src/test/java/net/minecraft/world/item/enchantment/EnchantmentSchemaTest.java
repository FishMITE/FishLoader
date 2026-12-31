package net.minecraft.world.item.enchantment;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnchantmentSchemaTest {
    @Test void costsAreInclusiveAndCanHaveGaps() {
        var definition = new EnchantmentDefinition(Component.literal("Test"), HolderSet.direct(),
                Optional.empty(), EnchantmentDefinition.Targets.EMPTY, 1024, 3,
                new EnchantmentDefinition.Cost(5, 10), new EnchantmentDefinition.Cost(9, 10),
                0, List.of(EnchantmentDefinition.SlotGroup.HAND), DataComponentMap.EMPTY);
        assertEquals(0, definition.levelForCost(4));
        assertEquals(1, definition.levelForCost(5));
        assertEquals(1, definition.levelForCost(9));
        assertEquals(0, definition.levelForCost(10));
        assertEquals(2, definition.levelForCost(15));
        assertEquals(3, definition.levelForCost(29));
        assertEquals(0, definition.levelForCost(30));
    }

    @Test void componentLevelsFitAnUnsignedByte() {
        var id = Identifier.parse("example:test");
        var max = ItemEnchantments.EMPTY.with(id, 255);
        var encoded = ItemEnchantments.CODEC.encodeStart(JsonOps.INSTANCE, max).getOrThrow();
        assertEquals(max, ItemEnchantments.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        assertThrows(IllegalArgumentException.class, () -> max.with(id, 256));
        for (int invalid : new int[]{0, 256, 32767}) {
            var json = JsonParser.parseString("{\"example:test\":" + invalid + "}");
            assertTrue(ItemEnchantments.CODEC.parse(JsonOps.INSTANCE, json).error().isPresent());
        }
    }

    @Test void equipmentDropsAlwaysAffectVictimAndRejectProjectileAsOwner() {
        var codec = TargetedConditionalEffect.equipmentDropsCodec(com.mojang.serialization.Codec.FLOAT);
        var input = JsonParser.parseString("""
                {"enchanted":"attacker","effect":0.25}
                """);
        var entry = codec.parse(JsonOps.INSTANCE, input).getOrThrow();
        assertEquals(EnchantmentTarget.ATTACKER, entry.enchanted());
        assertEquals(EnchantmentTarget.VICTIM, entry.affected());
        assertEquals(input, codec.encodeStart(JsonOps.INSTANCE, entry).getOrThrow());
        input.getAsJsonObject().addProperty("enchanted", "damaging_entity");
        assertTrue(codec.parse(JsonOps.INSTANCE, input).error().isPresent());
    }

    @Test void squaredLevelIncludesOffset() {
        var codec = LevelBasedValue.LevelsSquared.TYPE.codec();
        var json = JsonParser.parseString("{\"added\":1}");
        var value = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(10F, value.calculate(3));
        assertEquals(json, codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow());
    }
}

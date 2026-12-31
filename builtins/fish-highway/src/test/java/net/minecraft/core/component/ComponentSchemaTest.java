package net.minecraft.core.component;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.enchantment.Enchantable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ComponentSchemaTest {
    @Test void emptyComponentUsesCompound() {
        var ops = net.minecraft.nbt.NbtOps.INSTANCE;
        var unit = net.minecraft.util.Unit.INSTANCE;
        var tag = net.minecraft.util.Unit.CODEC.encodeStart(ops, unit).getOrThrow();
        assertTrue(tag instanceof net.minecraft.NBTTagCompound compound && compound.hasNoTags());
        assertSame(unit, net.minecraft.util.Unit.CODEC.parse(ops, tag).getOrThrow());
    }

    private static <T> T roundTrip(Codec<T> codec, String json) {
        var value = codec.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        var encoded = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow();
        assertEquals(value, codec.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        return value;
    }

    private static void reject(Codec<?> codec, String json) {
        assertTrue(codec.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).error().isPresent(), json);
    }

    @Test void foodAndUsage() {
        var food = roundTrip(DataComponents.Food.CODEC, "{\"nutrition\":2,\"saturation\":0.75}");
        assertEquals(.75f, food.saturation());
        assertFalse(food.canAlwaysEat());
        assertEquals(32, roundTrip(Consumable.CODEC, "{}").consumeTicks());
        assertEquals(9, roundTrip(Consumable.CODEC,
                "{\"animation\":\"drink\",\"sound\":\"minecraft:test\",\"consume_seconds\":0.45}").consumeTicks());
        assertEquals(25, roundTrip(UseCooldown.CODEC, "{\"seconds\":1.25}").ticks());
        assertEquals(99, roundTrip(UseRemainder.CODEC, "{\"id\":\"minecraft:stick\",\"count\":99}").count());
        reject(UseRemainder.CODEC, "{\"id\":\"minecraft:stick\",\"subtype\":2}");
        reject(UseCooldown.CODEC, "{\"ticks\":25}");
        reject(Consumable.CODEC, "{\"drink\":true}");
        reject(DataComponents.Food.CODEC, "{\"nutrition\":2,\"satiation\":3,\"always_eat\":true}");
    }

    @Test void equipment() {
        roundTrip(DataComponents.UNBREAKABLE.codec(), "{}");
        reject(DataComponents.UNBREAKABLE.codec(), "true");
        roundTrip(CookingFuel.CODEC, "{\"burn_time\":600,\"speed_multiplier\":1.5}");
        roundTrip(CookingFuel.CODEC, """
                {"burn_time":"minecraft:cooking/time_coal","speed_multiplier":"minecraft:cooking/speed_default"}
                """);
        roundTrip(Enchantable.CODEC, "{\"value\":4}");
        reject(CookingFuel.CODEC, "600");
        reject(Enchantable.CODEC, "4");
        assertEquals(1, roundTrip(Weapon.CODEC, "{}").itemDamagePerAttack());
        reject(Weapon.CODEC, "{\"melee_damage_bonus\":2}");
        assertEquals(7, roundTrip(BlocksAttacks.CODEC,
                "{\"item_damage\":{\"threshold\":1,\"base\":1,\"factor\":2}}").wear(3));
        reject(BlocksAttacks.CODEC, "{\"disable_ticks\":10}");
        roundTrip(BlockItemStateProperties.CODEC, "{\"facing\":\"east\"}");
    }

    @Test void specialItems() {
        var effect = roundTrip(PotionContents.CODEC, """
                {"custom_effects":[{"id":"minecraft:speed","duration":-1,"show_particles":false}]}
                """).customEffects().getFirst();
        assertFalse(effect.showIcon());
        assertEquals(-1, effect.duration());
        reject(PotionContents.CODEC, "{\"potion\":8194}");
        roundTrip(MapDecorations.CODEC, "{\"home\":{\"type\":\"minecraft:frame\",\"x\":1,\"z\":2,\"rotation\":45}}");
        roundTrip(Fireworks.CODEC, "{\"flight_duration\":255}");
        reject(Fireworks.CODEC, "{\"flight_duration\":256}");
        roundTrip(WritableBookContent.CODEC, "{\"pages\":[\"" + "x".repeat(1024) + "\"]}");
        reject(WritableBookContent.CODEC, "{\"pages\":[\"" + "x".repeat(1025) + "\"]}");
        var book = roundTrip(WrittenBookContent.CODEC, """
                {"title":{"raw":"title","filtered":"safe"},"author":"author",
                 "pages":[{"raw":{"text":"a","extra":["b"]},"filtered":"safe"}]}
                """);
        assertEquals("safe", book.title().get(true));
        assertEquals("ab", book.pages().getFirst().raw().getString());
    }

    @Test void predicateKeys() {
        reject(DataComponentPredicate.CODEC, "{\"?minecraft:damage\":{}}");
        reject(DataComponentPredicate.CODEC, "{\"minecraft:food\":{}}");
        roundTrip(DataComponentPredicate.CODEC, "{\"mite:harvest_level\":{\"value\":2}}");
    }
}

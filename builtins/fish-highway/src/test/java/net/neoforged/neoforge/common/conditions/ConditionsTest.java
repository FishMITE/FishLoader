package net.neoforged.neoforge.common.conditions;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JavaOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import static net.neoforged.neoforge.common.conditions.NeoForgeConditions.*;
import static org.junit.jupiter.api.Assertions.*;

class ConditionsTest {
    private static final ResourceKey<Registry<String>> ITEMS = ResourceKey.createRegistryKey(Identifier.parse("item"));
    private static final ResourceKey<Registry<String>> MAGIC = ResourceKey.createRegistryKey(Identifier.parse("test:magic"));
    private static final Identifier COPPER = Identifier.parse("test:copper");
    private static final TagKey<String> METALS = TagKey.create(ITEMS, Identifier.parse("c:metals"));
    private static final TagKey<String> EMPTY = TagKey.create(ITEMS, Identifier.parse("test:empty"));

    private static final class Items extends MappedRegistry<String> {
        Items() {
            super(ITEMS);
            Registry.register(this, COPPER, "copper");
            bindTags(Map.of(METALS, List.of(get(COPPER).orElseThrow()), EMPTY, List.of()));
            freeze();
        }
    }

    private final HolderLookup.Provider lookup = HolderLookup.Provider.create(new Items());
    private final ReloadConditions context = new ReloadConditions(lookup, "example"::equals);
    private final ConditionalOps<JsonElement> ops = new ConditionalOps<>(lookup.jsonOps(), context);

    @Test void builtinsAndNestedCombinationsRoundTrip() {
        var condition = and(always(), modLoaded("example"), itemRegistered("test", "copper"),
                not(itemTagEmpty("c:metals")), or(never(), tagEmpty(EMPTY)), not(registered(MAGIC, COPPER)));
        var json = ICondition.CODEC.encodeStart(JsonOps.INSTANCE, condition).getOrThrow();
        assertEquals("neoforge:and", json.getAsJsonObject().get("type").getAsString());
        var decoded = ICondition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(condition, decoded);
        assertTrue(decoded.test(context));
        assertFalse(decoded.test(ICondition.IContext.EMPTY));
        assertFalse(itemRegistered("test:missing").test(context));
        assertFalse(modLoaded("absent").test(context));
        assertEquals(JsonParser.parseString("""
                {"type":"neoforge:registered","value":"test:copper"}
                """), ICondition.CODEC.encodeStart(ops, itemRegistered(COPPER)).getOrThrow());
        assertTrue(and().test(context));
        assertFalse(or().test(context));
    }

    @Test void tagsDistinguishMissingEmptyAndPopulated() {
        var missing = TagKey.create(ITEMS, Identifier.parse("test:missing"));
        assertFalse(context.isTagLoaded(missing));
        assertTrue(context.isTagLoaded(EMPTY));
        assertTrue(tagEmpty(missing).test(context));
        assertTrue(itemTagEmpty("test", "empty").test(context));
        assertEquals("copper", context.getTag(METALS).iterator().next().value());
        assertFalse(tagEmpty(METALS).test(context));
    }

    @Test void beforeBindingAllowsRegistryLookupsAndRejectsTagReads() {
        var registry = new MappedRegistry<>(MAGIC);
        Registry.register(registry, COPPER, "copper");
        registry.freeze();
        var provider = HolderLookup.Provider.create(registry);
        var early = ReloadConditions.beforeTags(provider, "example"::equals);
        var scoped = new ConditionalOps<>(JsonOps.INSTANCE, provider, early);
        var key = ResourceKey.create(MAGIC, COPPER);
        assertTrue(registered(key).test(early));
        assertFalse(itemRegistered(COPPER).test(early));
        assertTrue(or(modLoaded("example"), tagEmpty(METALS)).test(early));
        assertFalse(and(never(), tagEmpty(METALS)).test(early));
        assertThrows(UnsupportedOperationException.class, () -> early.isTagLoaded(METALS));
        assertThrows(UnsupportedOperationException.class, () -> ICondition.IContext.TAGS_INVALID.getTag(METALS));
        var body = new JsonObject();
        ICondition.writeConditions(provider, body, registered(key), tagEmpty(METALS));
        var failure = assertThrows(JsonParseException.class, () -> ICondition.conditionsMatched(scoped, body));
        assertTrue(failure.getMessage().contains("neoforge:conditions[1]"));
        assertTrue(failure.getMessage().contains("before binding"));
        assertSame(registry, RegistryOps.lookup(provider.jsonOps(), MAGIC).getOrThrow());
        assertSame(registry, RegistryOps.lookup(scoped, MAGIC).getOrThrow());
    }

    @Test void skippedAndMalformedConditionsNeverDecodeBody() {
        var reads = new AtomicInteger();
        var body = Codec.PASSTHROUGH.xmap(value -> reads.incrementAndGet(), ignored -> { throw new AssertionError(); });
        var codec = ConditionalOps.createConditionalCodec(body);
        var skipped = JsonParser.parseString("""
                {"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"absent"}],"invalid":1}
                """);
        assertTrue(codec.parse(ops, skipped).getOrThrow().isEmpty());
        for (var invalid : List.of("null", "{}", "[{}]", "[null]",
                "[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"\"}]",
                "[{\"type\":\"neoforge:tag_empty\",\"tag\":\"test:\"}]",
                "[{\"type\":\"neoforge:never\"},{\"type\":\"other:unknown\"}]")) {
            var input = JsonParser.parseString("{\"neoforge:conditions\":" + invalid + "}");
            assertTrue(codec.parse(ops, input).isError(), invalid);
        }
        assertEquals(0, reads.get());
        assertEquals(1, codec.parse(ops, new JsonObject()).getOrThrow().orElseThrow());
    }

    @Test void inlineMapsStripOnlyMetadataAndKeepConditions() {
        var codec = ConditionalOps.createConditionalCodecWithConditions(Codec.unboundedMap(Codec.STRING, Codec.INT));
        var builder = WithConditions.builder(Map.of("count", 3)).addCondition(modLoaded("example"));
        var value = builder.build();
        builder.addCondition(never());
        var json = codec.encodeStart(ops, Optional.of(value)).getOrThrow();
        var expected = JsonParser.parseString("""
                {"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"example"}],"count":3}
                """);
        assertEquals(expected, json);
        assertEquals(value, codec.parse(ops, json).getOrThrow().orElseThrow());
        assertEquals(expected, json);
        assertFalse(ICondition.conditionsMatched(JsonOps.INSTANCE, json));
        assertTrue(ICondition.conditionsMatched(ops, json));
        assertThrows(IllegalArgumentException.class, () -> ICondition.writeConditions(lookup, json.getAsJsonObject(), always()));
    }

    @Test void wrappedListsCustomKeysAndPlainValues() {
        var codec = ConditionalOps.createConditionalCodecWithConditions(Codec.INT.listOf(), "test:if");
        var value = Optional.of(new WithConditions<>(List.of(1, 2), always()));
        var json = codec.encodeStart(ops, value).getOrThrow();
        assertEquals(JsonParser.parseString("""
                {"test:if":[{"type":"neoforge:always"}],"neoforge:value":[1,2]}
                """), json);
        assertEquals(value, codec.parse(ops, json).getOrThrow());
        var plain = Optional.of(new WithConditions<>(List.of(3)));
        assertEquals(JsonParser.parseString("[3]"), codec.encodeStart(ops, plain).getOrThrow());
        assertEquals(plain, codec.parse(ops, JsonParser.parseString("[3]")).getOrThrow());
        assertTrue(codec.encodeStart(ops, Optional.empty()).isError());
        assertTrue(codec.parse(JsonOps.COMPRESSED, json).isError());
    }

    @Test void listsFilterPerElementAndPreserveOrder() {
        var codec = ConditionalOps.decodeListWithElementConditions(Codec.INT);
        var input = JsonParser.parseString("""
                [1, {"neoforge:conditions":[{"type":"neoforge:never"}],"neoforge:value":"invalid"},
                 {"neoforge:conditions":[],"neoforge:value":2}, 3]
                """);
        assertEquals(List.of(1, 2, 3), codec.parse(ops, input).getOrThrow());
        assertTrue(codec.parse(ops, JsonParser.parseString("[1,\"invalid\"]")).isError());
    }

    @Test void registryAndConditionsSurviveFormatChange() {
        var java = ops.withParent(JavaOps.INSTANCE);
        assertSame(context, ConditionalOps.retrieveContext().codec().parse(java, Map.of()).getOrThrow());
        var codec = ConditionalOps.createConditionalCodecWithConditions(RegistryFixedCodec.create(ITEMS));
        var holder = lookup.registryOrThrow(ITEMS).get(COPPER).orElseThrow();
        var value = new WithConditions<net.minecraft.core.Holder<String>>(holder, modLoaded("example"));
        var encoded = codec.encodeStart(java, Optional.of(value)).getOrThrow();
        assertSame(holder, ICondition.getWithWithConditionsCodec(codec, java, encoded).orElseThrow());
        assertTrue(codec.parse(JavaOps.INSTANCE, encoded).getOrThrow().isEmpty());
    }

    @Test void reservedFieldsCannotOverwritePayload() {
        var codec = ConditionalOps.createConditionalCodecWithConditions(Codec.unboundedMap(Codec.STRING, Codec.INT));
        for (var field : List.of("neoforge:conditions", "neoforge:value")) {
            assertTrue(codec.encodeStart(ops, Optional.of(new WithConditions<>(Map.of(field, 2), always()))).isError());
        }
        assertTrue(codec.parse(ops, JsonParser.parseString("""
                {"neoforge:conditions":[],"neoforge:value":{},"other":1}
                """)).isError());
    }
}

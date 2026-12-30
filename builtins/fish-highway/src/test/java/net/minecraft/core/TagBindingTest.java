package net.minecraft.core;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.neoforged.neoforge.registries.holdersets.OrHolderSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TagBindingTest {
    static final ResourceKey<Registry<Integer>> TYPE = ResourceKey.createRegistryKey(Identifier.parse("test:numbers"));
    static final TagKey<Integer> GROUP = TagKey.create(TYPE, Identifier.parse("test:group"));
    static final TagKey<Integer> RUNTIME = TagKey.create(TYPE, Identifier.parse("test:runtime"));
    static final Identifier ONE = Identifier.parse("test:one");

    private final MappedRegistry<Integer> registry = new MappedRegistry<>(TYPE, Lifecycle.stable());
    private final Holder.Reference<Integer> first = Registry.registerForHolder(registry, ONE, 1);
    private final Holder.Reference<Integer> second = Registry.registerForHolder(registry, Identifier.parse("test:two"), 2);

    @Test void requiredReferencesReserveOnlyWritableSlots() {
        var lookup = TagLoader.ElementLookup.fromWritableRegistry(registry);
        assertTrue(lookup.get(ONE, false).isPresent());
        var id = Identifier.parse("test:reserved");
        assertTrue(lookup.get(id, false).isEmpty());
        var ref = lookup.get(id, true).orElseThrow();
        assertFalse(ref.isBound());
        assertSame(ref, registry.getOrThrow(ResourceKey.create(TYPE, id)));
        assertSame(ref, Registry.registerForHolder(registry, id, 3));
        registry.freeze();
        assertTrue(ref.isBound());
        assertThrows(IllegalStateException.class, registry::createRegistrationLookup);

        var intrusive = new MappedRegistry<>(TYPE, Lifecycle.stable(), true);
        var writable = TagLoader.ElementLookup.fromWritableRegistry(intrusive);
        assertTrue(writable.get(id, false).isEmpty());
        assertThrows(IllegalStateException.class, () -> writable.get(id, true));
        var unregistered = intrusive.createIntrusiveHolder(4);
        assertNull(unregistered.keyOrNull());
        assertThrows(IllegalStateException.class, intrusive::freeze);
    }

    @Test void freezeRejectsUnboundEntriesAndTags() {
        var lookup = registry.createRegistrationLookup();
        var tag = lookup.getOrThrow(GROUP);
        assertFalse(tag.isBound());
        assertThrows(IllegalStateException.class, tag::contents);
        assertThrows(IllegalStateException.class, () -> first.is(GROUP));
        assertThrows(IllegalStateException.class, registry::freeze);
        var missing = new MappedRegistry<>(TYPE);
        missing.createRegistrationLookup().getOrThrow(ResourceKey.create(TYPE, ONE));
        assertThrows(IllegalStateException.class, missing::freeze);
    }

    @Test void pendingLookupPreservesOwnersAndRebindsOnlyDeclaredSets() {
        var declared = registry.createRegistrationLookup().getOrThrow(GROUP);
        registry.bindAllTagsToEmpty();
        var frozen = new RegistryAccess.ImmutableRegistryAccess(List.of(registry)).freeze();
        var union = new OrHolderSet<>(new OrHolderSet<>(declared));
        assertFalse(union.isImmediatelyResolvable());
        assertEquals(0, union.size());
        var calls = new AtomicInteger();
        union.addInvalidationListener(calls::incrementAndGet);
        var pending = registry.prepareTagReload(new TagLoader.LoadResult<>(TYPE, Map.of(GROUP, List.of(first), RUNTIME, List.of(second))));
        var updated = HolderLookup.Provider.create(TagLoader.buildUpdatedLookups(frozen, List.of(pending)).stream());
        var retained = updated.getOrThrow(RUNTIME);
        assertFalse(retained.isBound());
        assertSame(declared, updated.getOrThrow(GROUP));
        assertTrue(first.canSerializeIn(updated.lookupOrThrow(TYPE)));
        assertThrows(UnsupportedOperationException.class, () -> pending.contents().get(GROUP).clear());
        assertFalse(first.is(GROUP));
        assertEquals(0, calls.get());
        pending.apply();
        assertSame(first, union.get(0));
        assertEquals(1, calls.get());
        registry.prepareTagReload(new TagLoader.LoadResult<>(TYPE, Map.of(GROUP, List.of(), RUNTIME, List.of(first)))).apply();
        assertEquals(2, calls.get());
        assertEquals(0, union.size());
        assertNotSame(retained, registry.getOrThrow(RUNTIME));
        assertSame(second, retained.get(0));
        assertFalse(retained.contains(second));
        assertTrue(retained.contains(first));
        assertEquals(0, second.tags().count());
    }

    @Test void refreezeCanPreserveOrDiscardRuntimeTags() {
        registry.bindTags(Map.of(GROUP, List.of(first)));
        registry.freeze();
        registry.prepareTagReload(new TagLoader.LoadResult<>(TYPE, Map.of(RUNTIME, List.of(second)))).apply();
        var retained = registry.getOrThrow(RUNTIME);
        registry.unfreeze(false);
        registry.freeze();
        assertSame(retained, registry.getOrThrow(RUNTIME));
        assertTrue(second.is(RUNTIME));

        registry.unfreeze(true);
        registry.bindTags(Map.of(GROUP, List.of(first)));
        registry.freeze();
        assertTrue(registry.get(RUNTIME).isEmpty());
        assertFalse(second.is(RUNTIME));
        assertTrue(first.is(GROUP));
    }

    @Test void directValuesCannotBecomeRegistryTagMembers() {
        registry.freeze();
        var pending = registry.prepareTagReload(new TagLoader.LoadResult<>(TYPE, Map.of(GROUP, List.of(Holder.direct(1)))));
        assertThrows(IllegalStateException.class, pending::apply);
    }

    @Test void codecChecksContextAndDistinguishesListAndInlineForms() {
        registry.bindTags(Map.of(GROUP, List.of(first)));
        registry.freeze();
        var ops = HolderLookup.Provider.create(registry).jsonOps();
        var foreign = new MappedRegistry<>(TYPE);
        foreign.freeze();
        var codec = RegistryCodecs.holderSet(TYPE);
        var hash = new JsonPrimitive("#test:group");
        assertSame(registry.getOrThrow(GROUP), codec.parse(ops, hash).getOrThrow());
        assertTrue(codec.parse(JsonOps.INSTANCE, hash).isError());
        assertTrue(codec.parse(HolderLookup.Provider.EMPTY.jsonOps(), hash).isError());
        assertTrue(codec.parse(HolderLookup.Provider.create(foreign).jsonOps(), hash).isError());
        assertTrue(codec.encodeStart(HolderLookup.Provider.create(foreign).jsonOps(), registry.getOrThrow(GROUP)).isError());
        assertTrue(codec.encodeStart(JsonOps.INSTANCE, registry.getOrThrow(GROUP)).isError());
        assertEquals("[]", codec.encodeStart(ops, HolderSet.empty()).getOrThrow().toString());
        assertEquals(new JsonPrimitive("test:one"), codec.encodeStart(ops, HolderSet.direct(first)).getOrThrow());
        var list = RegistryCodecs.holderSet(TYPE, true);
        assertTrue(list.encodeStart(ops, HolderSet.direct(first)).getOrThrow().isJsonArray());
        assertTrue(list.parse(ops, new JsonPrimitive("test:one")).isError());
        assertEquals(4, RegistryCodecs.holder(TYPE, Codec.INT).parse(ops, new JsonPrimitive(4)).getOrThrow().value());
        assertTrue(RegistryCodecs.holder(TYPE, Codec.INT, false).parse(ops, new JsonPrimitive(4)).isError());
        assertEquals(new JsonPrimitive(1), RegistryCodecs.holderSet(TYPE, Codec.INT)
                .encodeStart(JsonOps.INSTANCE, registry.getOrThrow(GROUP)).getOrThrow());
    }

    @Test void networkDiscriminatorsAndVanillaProjection() {
        registry.bindTags(Map.of(GROUP, List.of(second)));
        registry.freeze();
        var bytes = new ByteArrayOutputStream();
        var output = new DataOutputStream(bytes);
        var provider = HolderLookup.Provider.create(registry);
        var buf = new RegistryFriendlyByteBuf(output, provider);
        var codec = ByteBufCodecs.holderSet(TYPE);
        codec.encode(buf, HolderSet.empty());
        codec.encode(buf, HolderSet.direct(first, second));
        assertArrayEquals(new byte[]{1, 3, 0, 1}, bytes.toByteArray());
        bytes.reset();
        codec.encode(buf, registry.getOrThrow(GROUP));
        assertEquals(0, bytes.toByteArray()[0]);
        bytes.reset();
        var custom = new OrHolderSet<>(registry.getOrThrow(GROUP));
        codec.encode(buf, custom);
        assertTrue(bytes.toByteArray()[0] < 0);
        bytes.reset();
        codec.encode(new RegistryFriendlyByteBuf(output, provider, net.neoforged.neoforge.network.connection.ConnectionType.VANILLA), custom);
        assertArrayEquals(new byte[]{2, 1}, bytes.toByteArray());
    }
}

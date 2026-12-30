package org.moddedmite.fishloader.builtin.highway.game.reload;
import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.*;
import net.neoforged.neoforge.registries.RegistrySnapshot;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReloadWireTest {
    @Test void packetUsesPendingMembersAndNegotiatedIds() throws Exception {
        var key = ResourceKey.<String>createRegistryKey(Identifier.parse("test:order"));
        var a = Identifier.parse("test:a");
        var b = Identifier.parse("test:b");
        var tag = TagKey.create(key, a);
        var empty = TagKey.create(key, b);
        var server = new MappedRegistry<>(key);
        var client = new net.neoforged.neoforge.registries.RegistryBuilder<>(key).sync(true).create(Set.of());
        Registry.register(server, a, "a");
        Registry.register(server, b, "b");
        Registry.register(client, b, "b");
        Registry.register(client, a, "a");
        server.bindTags(Map.of(tag, List.of(server.get(a).orElseThrow())));
        server.freeze();
        client.freeze();
        var pending = server.prepareTagReload(new TagLoader.LoadResult<>(key, Map.of(
                tag, List.of(server.get(b).orElseThrow(), server.get(a).orElseThrow()), empty, List.of())));
        var tags = new IdentityHashMap<ResourceKey<? extends Registry<?>>, TagNetworkSerialization.NetworkPayload>();
        ReloadWire.collect(tags, server, List.of(pending));
        assertEquals(List.of(1, 0), tags.get(key).tags().get(a));
        var body = ReloadWire.encodeBody(new com.google.gson.JsonObject(), new ClientboundUpdateTagsPacket(tags));
        assertThrows(java.io.IOException.class, () -> ReloadWire.decode(Arrays.copyOf(body, body.length - 1)));
        assertThrows(java.io.IOException.class, () -> ReloadWire.decode(Arrays.copyOf(body, body.length + 1)));
        var decoded = ReloadWire.decode(body);
        assertFalse(decoded.metadata().has("tags"));
        var storage = new MappedRegistry.DataMaps<Void>(List.of(client));
        var batch = new MappedRegistry.DataMaps.Batch();
        batch.order(client, new RegistrySnapshot(List.of(a, b), Map.of()));
        var updates = new ArrayList<Registry.PendingTags<?>>();
        storage.prepareMaps(batch, () -> {
            ReloadWire.stage(client, decoded.packet().tags(), updates);
            return null;
        });
        assertTrue(client.get(tag).isEmpty());
        assertEquals(1, server.getOrThrow(tag).size());
        storage.publish(batch);
        updates.forEach(Registry.PendingTags::apply);
        assertEquals(List.of("b", "a"), client.getOrThrow(tag).stream().map(Holder::value).toList());
        assertEquals(0, client.getOrThrow(empty).size());
        updates.clear();
        ReloadWire.stage(client, new HashMap<>(), updates);
        updates.forEach(Registry.PendingTags::apply);
        assertTrue(client.get(tag).isEmpty());
        assertFalse(client.get(a).orElseThrow().is(tag));
    }

    @Test void onlyCompleteCurrentVersionCanApply() {
        var id = UUID.randomUUID();
        var bytes = new byte[ReloadWire.PART + 3];
        var first = new ReloadWire.Snapshot(new ReloadWire.Version(id,1,DataFiles.digest(bytes)),bytes);
        var next = new ReloadWire.Snapshot(new ReloadWire.Version(id,2,DataFiles.digest(bytes)),bytes);
        var receiver = new ReloadWire();
        assertThrows(IllegalArgumentException.class, () -> receiver.accept(first.frame(ReloadWire.PART)));
        assertNull(receiver.accept(first.frame(0)));
        assertNull(receiver.accept(next.frame(0)));
        assertThrows(IllegalArgumentException.class, () -> receiver.accept(first.frame(ReloadWire.PART)));
        assertArrayEquals(bytes, receiver.accept(next.frame(ReloadWire.PART)).body());
        assertThrows(IllegalArgumentException.class, () -> receiver.accept(first.frame(0)));
        var corrupt = new ReloadWire();
        corrupt.accept(first.frame(0));
        bytes[ReloadWire.PART]++;
        assertThrows(IllegalArgumentException.class, () -> corrupt.accept(first.frame(ReloadWire.PART)));
    }
}

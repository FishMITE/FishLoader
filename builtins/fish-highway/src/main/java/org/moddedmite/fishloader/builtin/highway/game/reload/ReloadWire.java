package org.moddedmite.fishloader.builtin.highway.game.reload;

import com.google.gson.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import static org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles.digest;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.registries.RegistryManager;
import net.neoforged.neoforge.registries.RegistrySnapshot;
import java.io.*;
import net.minecraft.resources.Identifier;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagNetworkSerialization.NetworkPayload;

final class ReloadWire {
    static final int PART = 28000, LIMIT = 24 << 20;
    record Version(UUID session, long number, byte[] hash) {
        byte[] token() {
            return ByteBuffer.allocate(56).putLong(session.getMostSignificantBits()).putLong(session.getLeastSignificantBits())
                    .putLong(number).put(hash).array();
        }
    }
    record Snapshot(Version version, byte[] body) {
        byte[] frame(int offset) {
            int size = Math.min(PART, body.length - offset);
            return ByteBuffer.allocate(64 + size).put(version.token()).putInt(body.length).putInt(offset)
                    .put(body, offset, size).array();
        }
    }
    // The snapshot must be validated before apply. Pending Named instances still expose the old members.
    static <T> void collect(Map<ResourceKey<? extends Registry<?>>, NetworkPayload> packet, Registry<T> registry,
                            List<Registry.PendingTags<?>> updates) {
        var tags = new HashMap<Identifier, IntList>();
        var pending = updates.stream().filter(update -> update.key() == registry.key()).findFirst();
        if (pending.isPresent()) {
            pending.get().contents().forEach((key, holders) -> tags.put(key.location(), ids(registry, holders)));
        } else {
            registry.getTags().forEach(set -> tags.put(set.key().location(), ids(registry, set)));
        }
        if (!tags.isEmpty()) packet.put(registry.key(), new NetworkPayload(tags));
    }

    private static <T> IntList ids(Registry<T> registry, Iterable<? extends Holder<?>> holders) {
        var result = new IntArrayList();
        for (var holder : holders) {
            if (!(holder instanceof Holder.Reference<?> reference))
                throw new IllegalStateException("Can't serialize unregistered value " + holder);
            var local = registry.get(reference.key().identifier()).orElseThrow();
            if (local != reference) throw new IllegalStateException("Foreign holder " + holder);
            result.add(registry.getId(local.value()));
        }
        return result;
    }

    static <T> void stage(Registry<T> registry, Map<ResourceKey<? extends Registry<?>>, NetworkPayload> tags,
                          List<Registry.PendingTags<?>> updates) {
        var payload = tags.remove(registry.key());
        // A complete Fish snapshot also replaces tables whose last tag was removed.
        updates.add(registry.prepareTagReload((payload == null ? NetworkPayload.EMPTY : payload).resolve(registry)));
    }

    record Decoded(JsonObject metadata, ClientboundUpdateTagsPacket packet) {}

    static Decoded decode(byte[] bytes) throws IOException {
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            int length = input.readInt();
            if (length <= 0 || length >= input.available()) throw new IOException("Invalid reload metadata length");
            var json = JsonParser.parseString(new String(input.readNBytes(length), StandardCharsets.UTF_8)).getAsJsonObject();
            var packet = ClientboundUpdateTagsPacket.STREAM_CODEC.decode(new FriendlyByteBuf(input));
            if (input.available() != 0) throw new IOException("Trailing tag packet bytes");
            return new Decoded(json, packet);
        } catch (RuntimeException error) {
            throw new IOException("Malformed server data", error);
        }
    }

    static byte[] encodeBody(JsonObject json, ClientboundUpdateTagsPacket packet) throws IOException {
        var metadata = json.toString().getBytes(StandardCharsets.UTF_8);
        var bytes = new ByteArrayOutputStream() {
            private void check(int size) {
                if (size > LIMIT - count) throw new IllegalArgumentException("Reload snapshot exceeds limit");
            }
            @Override public void write(int value) { check(1); super.write(value); }
            @Override public void write(byte[] data, int off, int len) { check(len); super.write(data, off, len); }
        };
        var output = new DataOutputStream(bytes);
        output.writeInt(metadata.length);
        output.write(metadata);
        ClientboundUpdateTagsPacket.STREAM_CODEC.encode(new FriendlyByteBuf(output), packet);
        return bytes.toByteArray();
    }

    static Snapshot encode(UUID session, long version, List<MappedRegistry<?>> registries, byte[] maps, GameData game, HolderLookup.Provider projection, List<Registry.PendingTags<?>> updates) throws IOException {
        var json = new JsonObject();
        var tags = new IdentityHashMap<ResourceKey<? extends Registry<?>>, NetworkPayload>();
        for (var registry : registries) collect(tags, registry, updates);
        var orders = new JsonObject();
        for (var entry : RegistryManager.getFrozenSnapshot().entrySet()) {
            var out = new ByteArrayOutputStream();
            RegistrySnapshot.STREAM_CODEC.encode(new FriendlyByteBuf(new DataOutputStream(out)), entry.getValue());
            orders.addProperty(entry.getKey().toString(), Base64.getEncoder().encodeToString(out.toByteArray()));
        }
        json.add("static_ids", orders);
        var entries = DatapackRegistries.INSTANCE.encode(projection, tags, updates);
        if (entries.size() > 0) json.add("registries", entries);
        json.addProperty("maps", Base64.getEncoder().encodeToString(maps));
        var recipes = new JsonObject();
        var names = game.recipes().manifest();
        for (int i = 0; i < names.size(); i += 2) recipes.add(names.get(i), JsonParser.parseString(names.get(i+1)));
        json.add("recipe", recipes);
        var priorities = new JsonObject();
        game.recipes().priorities().getRecipePriorities().forEach((id, value) -> priorities.addProperty(id.identifier().toString(), value));
        json.add("recipe_priorities", priorities);
        var properties = new JsonObject();
        game.recipes().properties().forEach((key, set) -> {
            var items = new JsonArray();
            set.items().stream().sorted().forEach(item -> items.add(item.toString()));
            properties.add(key.identifier().toString(), items);
        });
        json.add("recipe_properties", properties);
        var advancements = new JsonObject();
        game.advancements().definitions().forEach((id, def) -> advancements.add(id.toString(),
                org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.CODEC
                        .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, def).getOrThrow()));
        json.add("advancement", advancements);
        var bytes = encodeBody(json, new ClientboundUpdateTagsPacket(tags));
        if (bytes.length > LIMIT) throw new IllegalArgumentException("Server data exceeds 24 MiB");
        return new Snapshot(new Version(session, version, digest(bytes)), bytes);
    }

    private ByteBuffer pending;
    private Version current;
    Snapshot accept(byte[] frame) {
        if (frame.length <= 64 || frame.length > PART + 64) throw new IllegalArgumentException("Invalid reload frame");
        var input = ByteBuffer.wrap(frame);
        var version = new Version(new UUID(input.getLong(),input.getLong()), input.getLong(), Arrays.copyOfRange(frame,24,56));
        input.position(56);
        int length = input.getInt(), offset = input.getInt();
        if (length <= 0 || length > LIMIT || offset < 0 || offset >= length || input.remaining() != Math.min(PART,length-offset))
            throw new IllegalArgumentException("Invalid reload size");
        if (offset == 0) {
            if (current != null && (!version.session.equals(current.session) || version.number <= current.number))
                throw new IllegalArgumentException("Stale reload");
            current = version;
            pending = ByteBuffer.allocate(length);
        }
        if (pending == null || pending.capacity() != length || pending.position() != offset ||
                !Arrays.equals(version.token(),current.token())) throw new IllegalArgumentException("Out of order reload");
        pending.put(input);
        if (pending.hasRemaining()) return null;
        byte[] bytes = pending.array();
        pending = null;
        if (!Arrays.equals(digest(bytes),version.hash)) throw new IllegalArgumentException("Corrupt reload");
        return new Snapshot(version, bytes);
    }
}

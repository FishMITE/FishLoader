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
import net.minecraft.tags.TagKey;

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
    static <T> JsonObject tags(MappedRegistry<T> registry) {
        var json = new JsonObject();
        for (var key : registry.getTagNames()) {
            var ids = new JsonArray();
            registry.getTag(key).orElseThrow().stream().forEach(h -> ids.add(registry.getKey(h.value()).toString()));
            json.add(key.identifier().toString(), ids);
        }
        return json;
    }

    static <T> void stage(MappedRegistry<T> registry, JsonObject json, MappedRegistry.DataMaps.Batch batch) {
        var tags = new LinkedHashMap<TagKey<T>,List<Holder.Reference<T>>>();
        for (var entry : json.entrySet()) {
            var members = new ArrayList<Holder.Reference<T>>();
            for (var id : entry.getValue().getAsJsonArray())
                members.add(registry.getHolder(Identifier.parse(id.getAsString())).orElseThrow());
            tags.put(TagKey.create(registry.key(), Identifier.parse(entry.getKey())), members);
        }
        batch.tags(registry, tags);
    }

    static Snapshot encode(UUID session, long version, List<MappedRegistry<?>> registries, byte[] maps, GameData game, HolderLookup.Provider projection) throws IOException {
        var json = new JsonObject();
        var tags = new JsonObject();
        for (var registry : registries) tags.add(registry.key().identifier().toString(), tags(registry));
        var orders = new JsonObject();
        for (var entry : RegistryManager.getFrozenSnapshot().entrySet()) {
            var out = new ByteArrayOutputStream();
            RegistrySnapshot.STREAM_CODEC.encode(new FriendlyByteBuf(new DataOutputStream(out)), entry.getValue());
            orders.addProperty(entry.getKey().toString(), Base64.getEncoder().encodeToString(out.toByteArray()));
        }
        json.add("static_ids", orders);
        var entries = DatapackRegistries.INSTANCE.encode(projection, tags);
        if (entries.size() > 0) json.add("registries", entries);
        json.add("tags", tags);
        json.addProperty("maps", Base64.getEncoder().encodeToString(maps));
        var recipes = new JsonObject();
        var names = game.recipes().manifest();
        for (int i = 0; i < names.size(); i += 2) recipes.add(names.get(i), JsonParser.parseString(names.get(i+1)));
        json.add("recipe", recipes);
        var priorities = new JsonObject();
        game.recipes().priorities().getRecipePriorities().forEach((id, value) -> priorities.addProperty(id.toString(), value));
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
        var bytes = json.toString().getBytes(StandardCharsets.UTF_8);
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

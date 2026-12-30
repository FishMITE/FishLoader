package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;

import com.google.gson.*;
import com.mojang.serialization.Codec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.datamaps.*;

/** Per-client connection state. Remote connections exchange full snapshots, local connections share registries. */
public final class DataMapSync {
    private static final int LIMIT = 8 * 1024 * 1024;

    static String name(DataMapType<?,?> type) {
        return type.registryKey().identifier() + "/" + type.id();
    }

    static byte[] encode(HolderLookup.Provider lookup, List<DataMapType<?,?>> types, MappedRegistry.DataMaps.Batch batch) {
        var json = new JsonObject();
        for (var type : types) {
            if (type.networkCodec() != null) json.add(name(type), encodeOne(lookup, type, batch));
        }
        var bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > LIMIT) throw new IllegalArgumentException("Data map snapshot exceeds 8 MiB");
        return bytes;
    }

    private static <R,T> JsonElement encodeOne(HolderLookup.Provider lookup, DataMapType<R,T> type,
                                               MappedRegistry.DataMaps.Batch batch) {
        return Codec.unboundedMap(ResourceKey.codec(type.registryKey()), type.networkCodec())
                .encodeStart(net.minecraft.resources.RegistryOps.forLookup(lookup), batch.get(type)).getOrThrow();
    }

    static MappedRegistry.DataMaps.Batch decode(HolderLookup.Provider lookup, List<DataMapType<?,?>> types,
                                                MappedRegistry.DataMaps.Batch local, byte[] bytes) {
        if (bytes.length > LIMIT) throw new IllegalArgumentException("Oversized data map snapshot");
        var json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        var next = local.copy();
        for (var type : types) {
            if (type.networkCodec() == null) continue;
            var data = json.get(name(type));
            if (data == null && type.mandatorySync()) throw new IllegalArgumentException("Missing " + name(type));
            decodeOne(lookup, type, next, data);
        }
        return next;
    }

    private static <R,T> void decodeOne(HolderLookup.Provider lookup, DataMapType<R,T> type,
                                        MappedRegistry.DataMaps.Batch next, JsonElement data) {
        var registry = (MappedRegistry<R>) lookup.registryOrThrow(type.registryKey());
        if (data != null) {
            var values = Codec.unboundedMap(ResourceKey.codec(type.registryKey()), type.networkCodec())
                    .parse(net.minecraft.resources.RegistryOps.forLookup(lookup), data).getOrThrow();
            next.put(registry, type, values);
        } else if (type instanceof AdvancedDataMapType<R,T,?> advanced && advanced.getClientDefaults() != null) {
            var defaults = new LinkedHashMap<ResourceKey<R>,T>();
            advanced.getClientDefaults().accept(defaults::put);
            next.put(registry, type, defaults);
        }
    }

    private ReloadWire receiver = new ReloadWire();
    private byte[] token;
    private final Runnable refreshSearch;
    private boolean configured;

    public DataMapSync(Runnable refreshSearch) {
        this.refreshSearch = Objects.requireNonNull(refreshSearch);
    }

    void tagsReceived(boolean integrated) {
        boolean configuring = !configured;
        configured = true;
        HighwayResourceReload.clientTags(integrated, configuring);
        refreshSearch.run();
    }

    public void integratedTags() {
        // The integrated server already applied the shared holders on the server thread.
        tagsReceived(true);
    }

    public boolean versioned() { return token != null; }

    public void receiveVersion(net.minecraft.INetworkManager network, Packet250CustomPayload packet, AdvancementSync progress)
            throws java.io.IOException {
        if (ReloadSync.PROGRESS.equals(packet.channel)) {
            if (token != null && packet.data.length > 56 && Arrays.equals(token,Arrays.copyOf(packet.data,56)))
                progress.receive(new Packet250CustomPayload("fish:advancements",Arrays.copyOfRange(packet.data,56,packet.data.length)));
            return;
        }
        var snapshot = receiver.accept(packet.data);
        if (snapshot == null) return;
        HighwayResourceReload.receive(this,snapshot);
        token = snapshot.version().token();
        if (!org.moddedmite.fishloader.builtin.highway.game.network.BuiltinPayload.send(
                org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession.of(network), ReloadSync.ACK, token))
            throw new java.io.IOException("Missing reload acknowledgement channel");
    }

    public void close() {
        receiver = new ReloadWire();
        token = null;
        configured = false;
        HighwayResourceReload.disconnect(this);
    }
}

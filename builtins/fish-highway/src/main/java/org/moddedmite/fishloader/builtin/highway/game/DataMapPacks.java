package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.JsonElement;
import org.moddedmite.fishloader.builtin.highway.api.DataMapLayers;
import org.moddedmite.fishloader.builtin.highway.api.DataMapLayers.Layer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.registries.DataMapLoader;
import net.neoforged.neoforge.registries.datamaps.*;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.highway.api.ConditionDiagnostics;

public final class DataMapPacks {
    private static volatile DataMapPacks active;
    private volatile byte[] encoded;
    private volatile DataMapReport diagnostics;
    private MappedRegistry.DataMaps.Batch local;
    private DataMapSync connection;

    static byte[] snapshot() { return active.encoded; }

    static synchronized void remote(DataMapSync source, byte[] bytes) {
        var maps = active;
        if (maps == null || bytes == null && maps.connection != source) return;
        var next = bytes == null ? maps.local : DataMapSync.decode(maps.lookup, maps.types, maps.local, bytes);
        maps.storage.publish(next);
        maps.connection = bytes == null ? null : source;
        var cause = bytes == null ? DataMapsUpdatedEvent.UpdateCause.CLIENT_DEFAULT : DataMapsUpdatedEvent.UpdateCause.CLIENT_SYNC;
        for (var registry : maps.registries.values())
            if (maps.types.stream().anyMatch(t -> t.networkCodec() != null && t.registryKey().equals(registry.key())))
                NeoForge.EVENT_BUS.post(new DataMapsUpdatedEvent(maps.lookup, registry, cause));
    }
    private final HolderLookup.Provider lookup;
    private final List<DataMapType<?, ?>> types;
    private final SortedMap<Identifier, MappedRegistry<?>> registries = new TreeMap<>();
    private final MappedRegistry.DataMaps storage;
    private final AtomicBoolean loading = new AtomicBoolean();

    DataMapPacks(HolderLookup.Provider lookup, List<DataMapType<?, ?>> types) {
        this.lookup = lookup;
        this.types = List.copyOf(types);
        for (var type : types) {
            var registry = lookup.registryOrThrow(type.registryKey());
            if (!(registry instanceof MappedRegistry<?> mapped))
                throw new IllegalArgumentException("Unsupported data map registry " + registry.key());
            registries.put(registry.key().identifier(), mapped);
        }
        storage = new MappedRegistry.DataMaps(registries.values());
    }

    static void install() {
        var lookup = HolderLookup.Provider.builtins();
        var all = RegistryBootstrap.dataMaps().values().stream().flatMap(m -> m.values().stream()).toList();
        DataMapLayers.bindDynamic(all.stream().filter(t -> lookup.lookupRegistry(t.registryKey()).isEmpty()).toList());
        var maps = new DataMapPacks(lookup, all.stream().filter(t -> lookup.lookupRegistry(t.registryKey()).isPresent()).toList());
        try {
            maps.load(FishLoader.dataRoots(), DataFiles.conditions(true), DataFiles.REPORT, NeoForge.EVENT_BUS::post);
            var supported = new TreeSet<String>();
            var required = new TreeSet<String>();
            var attachments = net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES;
            for (var id : attachments.keySet()) if (attachments.getValue(id).syncHandler() != null) {
                String key = "fish-attachment/" + id;
                if (key.length() > 255) throw new IllegalArgumentException("Attachment name too long " + key);
                supported.add(key);
                required.add(key);
            }
            for (var type : maps.types) if (type.networkCodec() != null) {
                String key = "fish-map/" + DataMapSync.name(type);
                if (key.length() > 255) throw new IllegalArgumentException("Data map name too long " + key);
                supported.add(key);
                if (type.mandatorySync()) required.add(key);
            }
            org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake.of(net.minecraft.Packet.class)
                    .maps(supported, required);
            active = maps;
            org.moddedmite.fishloader.builtin.highway.api.DataMapDiagnostics.of(net.minecraft.Packet.class)
                    .bind((action, args) -> maps.diagnostics.query(action, args));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static synchronized void reload() throws IOException {
        if (!RegistryBootstrap.frozen()) throw new IllegalStateException("Registries not ready");
        if (active.connection != null) throw new IllegalStateException("Cannot reload remote server data locally");
        active.load(FishLoader.dataRoots(), DataFiles.conditions(true), null, NeoForge.EVENT_BUS::post);
        DataMapSender.broadcast();
    }

    void load(Map<String, List<Path>> roots, ConditionalOps<JsonElement> ops, ConditionDiagnostics report,
              Consumer<DataMapsUpdatedEvent> notify) throws IOException {
        if (!loading.compareAndSet(false, true)) throw new IllegalStateException("Nested data map reload");
        try {
            var batch = new MappedRegistry.DataMaps.Batch();
            var diagnostics = new DataMapReport(lookup, types, batch);
            var layers = new TreeMap<Identifier, Layer<?, ?>>();
            for (var type : types) add(layers, type);
            if (layers.isEmpty()) return;
            for (var mod : roots.entrySet()) {
                for (var root : mod.getValue()) {
                    DataFiles.read(mod.getKey(), root, DataMapLoader.PATH, (id, origin, json) -> {
                        var layer = layers.get(id);
                        if (layer != null) layer.apply(ops, json, change -> diagnostics.record(
                                DataMapSync.name(layer.type()), mod.getKey(), origin, change));
                        else if (DataMapLayers.dynamic().stream().noneMatch(t -> DataMapLayers.path(t).equals(id)))
                            System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Unknown data map " + origin);
                    }, ops, report);
                }
            }
            layers.values().forEach(layer -> layer.stage(batch));
            var wire = DataMapSync.encode(lookup, types, batch);
            storage.publish(batch);
            local = batch;
            encoded = wire;
            this.diagnostics = diagnostics;
            if (Boolean.getBoolean("fish.debug.dumpDataMaps")) {
                try { diagnostics.query("dump", ""); }
                catch (IOException | RuntimeException e) {
                    System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Cannot dump data maps", e);
                }
            }
            // Listeners see the entire committed snapshot. Notification failures cannot undo publication.
            for (var registry : registries.values())
                notify.accept(new DataMapsUpdatedEvent(lookup, registry, DataMapsUpdatedEvent.UpdateCause.SERVER_RELOAD));
        } finally {
            loading.set(false);
        }
    }

    private <R, T> void add(Map<Identifier, Layer<?, ?>> layers, DataMapType<R, T> type) {
        var path = DataMapLayers.path(type);
        var registry = (MappedRegistry<R>) lookup.registryOrThrow(type.registryKey());
        if (layers.putIfAbsent(path, new Layer<>(registry, type)) != null)
            throw new IllegalArgumentException("Ambiguous data map path " + path);
    }
}

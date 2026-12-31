package org.moddedmite.fishloader.builtin.highway.game.reload;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierReport;
import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.resources.StartupTags;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;

import com.google.gson.JsonElement;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.tags.TagLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponentInitializers;
import net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.FileToIdConverter;
import net.neoforged.neoforge.registries.RegistrySnapshot;
import net.neoforged.neoforge.registries.RegistryManager;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;
import net.neoforged.neoforge.registries.datamaps.AdvancedDataMapType;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.DungeonMobs;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults;
import net.neoforged.neoforge.registries.DataMapLoader;
import net.neoforged.neoforge.registries.datamaps.*;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import org.moddedmite.fishloader.builtin.highway.api.DataMapLayers.Layer;
import org.moddedmite.fishloader.builtin.highway.api.DataMapLayers;

public final class HighwayResourceReload {
    public static net.minecraft.world.item.crafting.RecipeManager currentRecipes() {
        var session = active;
        return session == null || session.listeners() == null ? null : session.listeners().getRecipeManager();
    }
    private static volatile HighwayResourceReload active;
    private ServerLanguages languages;
    private record Snapshot(MappedRegistry.DataMaps.Batch batch, DataMapReport diagnostics,
                            List<HighwayResourceManager.Root> selection, long version, boolean changedTags,
                            ReloadableServerResources listeners, GameData game, ReloadWire.Snapshot wire, DatapackRegistries.Remote remote,
                            DatapackRegistryReport tables, Map<String, String> translations,
                            Map<DataFiles.Source, String> files) {}
    private Snapshot local() { return storage.state(); }

    public static ReloadableServerResources serverResources() {
        var maps = active;
        var resources = maps == null ? null : maps.listeners();
        if (resources == null) throw new IllegalStateException("No active server data session");
        return resources;
    }

    public static GameData game() {
        var maps = active;
        return maps == null ? null : maps.local().game;
    }

    public static void installGame(HighwayResourceManager resources) {
        try {
            var maps = active;
            var game = GameData.prepare(resources, DataFiles.REPORT, null, maps.lookup, null);
            var old = maps.local();
            var next = new Snapshot(old.batch, old.diagnostics, old.selection, old.version,
                    old.changedTags, old.listeners, game, null, null, old.tables, old.translations, old.files);
            NativeRecipes.switchTo(null, game.recipes(), () -> maps.storage.publish(old.batch, next));
            maps.baseline = next;
            ModifierReport.install();
            org.moddedmite.fishloader.builtin.highway.api.diagnostics.ReloadDiagnostics.of(net.minecraft.Packet.class)
                    .bind(HighwayResourceReload::command);
            BiomeRules.bind();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public static Set<String> registrySignatures() {
        var signatures = new TreeSet<>(DatapackRegistries.INSTANCE.signatures());
        RegistryManager.getFrozenSnapshot().keySet().forEach(id -> signatures.add("fish-static/" + id));
        return signatures;
    }

    /** Published world snapshot on the logical server or synchronized view on a remote client. */
    public static HolderLookup.Provider currentRegistries() {
        var maps = active;
        if (maps == null) return HolderLookup.Provider.builtins();
        var current = maps.local();
        if (current.remote != null) return current.remote.lookup();
        return current.listeners == null ? maps.lookup : current.listeners.registries();
    }

    public static HolderLookup.Provider clientRegistries() {
        var maps = active;
        if (maps == null) return HolderLookup.Provider.builtins();
        var current = maps.local();
        if (current.remote != null) return current.remote.lookup();
        return current.listeners == null ? maps.lookup :
                DatapackRegistries.INSTANCE.projection(maps.lookup, current.listeners.registries());
    }

    public static boolean requiresDefinitionSync() {
        var maps = active;
        if (maps == null || maps.baseline.game == null) return false;
        var current = maps.local().game;
        var baseline = maps.baseline.game;
        return !current.recipes().properties().equals(baseline.recipes().properties())
                || !current.recipes().priorities().equals(baseline.recipes().priorities())
                || !current.recipes().manifest().equals(baseline.recipes().manifest())
                || !current.advancements().definitions().equals(baseline.advancements().definitions());
    }

    private UUID sessionId;
    static ReloadWire.Snapshot wire() { return active.local().wire; }

    static synchronized void receive(DataMapSync source, ReloadWire.Snapshot payload) throws IOException {
        var maps = active;
        if (maps.session != null || maps.connection != null && maps.connection != source)
            throw new IOException("Inactive server connection");
        var body = ReloadWire.decode(payload.body());
        var json = body.metadata();
        var tags = body.packet().tags();
        var mapping = org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection.ids();
        tags.replaceAll(mapping::localTags);
        var resources = HighwayResourceManager.remote(json);
        var base = maps.baseline;
        var batch = base.batch.copy();
        var updates = new ArrayList<Registry.PendingTags<?>>();
        var orders = json.getAsJsonObject("static_ids");
        for (var registry : maps.tagged) {
            if (!registry.usesSnapshot()) continue;
            var name = registry.key().identifier().toString();
            var ids = orders == null ? null : orders.remove(name);
            if (ids == null) throw new IOException("Missing synchronized registry " + name);
            var bytes = Base64.getDecoder().decode(ids.getAsString());
            var input = new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes));
            batch.order(registry, RegistrySnapshot.STREAM_CODEC.decode(new net.minecraft.network.FriendlyByteBuf(input)));
            if (input.available() != 0) throw new IOException("Trailing registry data for " + name);
        }
        if (orders != null && orders.size() != 0) throw new IOException("Unexpected registries " + orders.keySet());
        var next = maps.storage.prepareMaps(batch, () -> {
            for (var registry : maps.tagged) ReloadWire.stage(registry, tags, updates);
            var bytes = Base64.getDecoder().decode(json.get("maps").getAsString());
            var entries = json.has("registries") ? json.getAsJsonObject("registries") : new com.google.gson.JsonObject();
            var pending = new ReloadConditions(updates, maps.lookup, id -> false);
            var remote = DatapackRegistries.INSTANCE.receive(entries, tags, maps.lookup, pending.registries(),
                    maps.local().remote, maps.storage, updates);
            if (!tags.isEmpty()) throw new IOException("Unexpected tag registries " + tags.keySet());
            var decoded = DataMapSync.decode(remote.lookup(), maps.networkTypes(remote.lookup()), batch, bytes);
            var conditions = new ReloadConditions(
                    updates, remote.lookup(), DataFiles.conditions(remote.lookup(), true).conditionContext()::isModLoaded);
            var recipes = CraftingPacks.receive(resources, remote.lookup(), json.getAsJsonObject("recipe_properties"), conditions);
            var advancements = AdvancementPacks.prepare(resources, null, recipes,
                    new ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE, conditions.registries(), conditions));
            var existing = maps.local().game.advancements();
            if (existing.definitions().equals(advancements.definitions())) advancements = existing;
            var g = base.game;
            var game = new GameData(g.loot(),g.biomes(),g.generation(),g.structures(),g.report(),recipes,advancements);
            return new Snapshot(decoded,base.diagnostics,base.selection,payload.version().number(),maps.changed(updates),null,game,payload,remote,DatapackRegistryReport.EMPTY,Map.of(),Map.of());
        });
        var defaults = NativeItemDefaults.prepare(new ReloadConditions(updates, next.remote.lookup(), id -> false).registries());
        NativeRecipes.switchTo(maps.local().game.recipes(), next.game.recipes(), () -> {
            updates.forEach(Registry.PendingTags::apply);
            maps.storage.publish(next.batch,next);
            defaults.apply();
        });
        maps.connection = source;
        source.tagsReceived(false);
        maps.clientEvents(DataMapsUpdatedEvent.UpdateCause.CLIENT_SYNC);
    }

    // Configuration binds defaults once per connection. Play updates only notify tag consumers.
    static void clientTags(boolean integrated, boolean configuring) {
        var registries = access(clientRegistries());
        if (configuring) post(NeoForge.EVENT_BUS::post, new DefaultDataComponentsBoundEvent(true, integrated));
        post(NeoForge.EVENT_BUS::post, new TagsUpdatedEvent.ClientPacketReceived(registries, integrated));
    }

    private Snapshot baseline;
    private DataMapSync connection;
    public interface SaveDirectory { Path highway$dataDirectory(); }
    private record Session(Object server, Path save, Thread thread) {}
    private volatile Session session;

    public static void requireServerThread() {
        var current = active == null ? null : active.session;
        if (current == null || current.thread != Thread.currentThread())
            throw new IllegalStateException("Expected active server thread");
    }

    long version() { return local().version; }

    /** Whether the current static tags differ from the bootstrap snapshot. */
    public static boolean requiresTagSync() { return active != null && active.local().changedTags; }

    static synchronized void disconnect(DataMapSync source) {
        var maps = active;
        if (maps == null || maps.connection != source) return;
        var base = maps.baseline;
        NativeRecipes.switchTo(maps.local().game.recipes(), base.game.recipes(), () -> {
            maps.restoreTags();
            maps.storage.publish(base.batch,base);
            NativeItemDefaults.restoreDefaults();
        });
        maps.connection = null;
        maps.clientEvents(DataMapsUpdatedEvent.UpdateCause.CLIENT_DEFAULT);
    }

    private List<DataMapType<?, ?>> networkTypes(HolderLookup.Provider view) {
        var result = new ArrayList<>(types);
        for (var type : dynamicTypes)
            if (type.networkCodec() != null && view.lookupRegistry(type.registryKey()).isPresent()) result.add(type);
        return result;
    }

    private void clientEvents(DataMapsUpdatedEvent.UpdateCause cause) {
        var view = clientRegistries();
        var notified = new LinkedHashSet<Registry<?>>();
        for (var type : networkTypes(view))
            if (type.networkCodec() != null) notified.add(view.registryOrThrow(type.registryKey()));
        for (var registry : notified)
            post(NeoForge.EVENT_BUS::post, new DataMapsUpdatedEvent(view, registry, cause));
    }
    private final HolderLookup.Provider lookup;
    private final DataComponentInitializers initializers;
    private final List<DataMapType<?, ?>> types;
    private List<DataMapType<?, ?>> dynamicTypes = List.of();
    private final SortedMap<Identifier, MappedRegistry<?>> registries = new TreeMap<>();
    private final List<MappedRegistry<?>> tagged;
    private final Map<Registry<?>, TagLoader.LoadResult<?>> initial = new LinkedHashMap<>();

    static RegistryAccess.Frozen access(HolderLookup.Provider lookup) {
        if (lookup instanceof RegistryAccess.Frozen frozen) return frozen;
        return new RegistryAccess.ImmutableRegistryAccess(lookup.listRegistries()
                .map(r -> (Registry<?>) r).toList()).freeze();
    }

    private static <T> TagLoader.LoadResult<T> snapshotTags(Registry<T> registry) {
        var tags = registry.listTags().collect(java.util.stream.Collectors.toMap(HolderSet.Named::key, HolderSet.Named::contents));
        return new TagLoader.LoadResult<>(registry.key(), tags);
    }

    private <T> void capture(Registry<T> registry) { initial.put(registry, snapshotTags(registry)); }

    private boolean changed(List<Registry.PendingTags<?>> updates) {
        for (var registry : tagged) {
            var update = updates.stream().filter(u -> u.key() == registry.key()).findFirst();
            if (!initial.get(registry).tags().equals(update.isPresent() ? update.get().contents() : snapshotTags(registry).tags()))
                return true;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private <T> void restoreTags(Registry<T> registry) {
        registry.prepareTagReload((TagLoader.LoadResult<T>) initial.get(registry)).apply();
    }

    private void restoreTags() { tagged.forEach(this::restoreTags); }

    private final MappedRegistry.DataMaps<Snapshot> storage;
    private final AtomicBoolean loading = new AtomicBoolean();

    HighwayResourceReload(HolderLookup.Provider lookup, List<DataMapType<?, ?>> types) {
        this(lookup, types, List.of());
    }

    HighwayResourceReload(HolderLookup.Provider lookup, List<DataMapType<?, ?>> types, List<MappedRegistry<?>> tagged) {
        this(lookup, types, tagged, new DataComponentInitializers());
    }

    private HighwayResourceReload(HolderLookup.Provider lookup, List<DataMapType<?, ?>> types,
                                  List<MappedRegistry<?>> tagged, DataComponentInitializers initializers) {
        this.initializers = initializers;
        this.tagged = List.copyOf(tagged);
        tagged.forEach(this::capture);
        this.lookup = lookup;
        this.types = List.copyOf(types);
        for (var type : types) {
            var registry = lookup.registryOrThrow(type.registryKey());
            if (!(registry instanceof MappedRegistry<?> mapped))
                throw new IllegalArgumentException("Unsupported data map registry " + registry.key());
            registries.put(registry.key().identifier(), mapped);
        }
        var owners = new LinkedHashSet<>(tagged);
        owners.addAll(registries.values());
        storage = new MappedRegistry.DataMaps<>(owners);
    }

    public static void install(StartupTags tags) {
        var lookup = HolderLookup.Provider.builtins();
        var all = RegistryBootstrap.dataMaps().values().stream().flatMap(m -> m.values().stream()).toList();
        DataMapLayers.bindDynamic(all.stream().filter(t -> lookup.lookupRegistry(t.registryKey()).isEmpty() && !DatapackRegistries.INSTANCE.contains(t.registryKey())).toList());
        var maps = new HighwayResourceReload(lookup, all.stream().filter(t -> lookup.lookupRegistry(t.registryKey()).isPresent()).toList(),
                tags.registries(), BuiltInRegistries.DATA_COMPONENT_INITIALIZERS);
        if (org.moddedmite.fishloader.api.Loader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.SERVER)
            maps.languages = new ServerLanguages();
        maps.dynamicTypes = all.stream().filter(t -> DatapackRegistries.INSTANCE.contains(t.registryKey())).toList();
        try {
            maps.apply(tags.resources(), null, DataFiles.conditions(true), DataFiles.REPORT, () -> {}, NeoForge.EVENT_BUS::post);
            var supported = new TreeSet<String>();
            var required = new TreeSet<String>();
            var attachments = net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES;
            for (var id : attachments.keySet()) if (attachments.getValue(id).syncHandler() != null) {
                String key = "fish-attachment/" + id;
                if (key.length() > 255) throw new IllegalArgumentException("Attachment name too long " + key);
                supported.add(key);
                required.add(key);
            }
            supported.addAll(registrySignatures());
            required.addAll(registrySignatures());
            for (var type : all) if (type.networkCodec() != null) {
                String key = "fish-map/" + DataMapSync.name(type);
                if (key.length() > 255) throw new IllegalArgumentException("Data map name too long " + key);
                supported.add(key);
                if (type.mandatorySync()) required.add(key);
            }
            org.moddedmite.fishloader.builtin.highway.api.RegistryHandshake.of(net.minecraft.Packet.class)
                    .maps(supported, required);
            active = maps;
            org.moddedmite.fishloader.builtin.highway.api.diagnostics.DataMapDiagnostics.of(net.minecraft.Packet.class)
                    .bind((action, args) -> maps.local().diagnostics.query(action, args));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static synchronized void open(Object server, Path save) throws IOException {
        if (active.session != null) {
            if (active.session.server == server && active.session.save.equals(save)) return;
            throw new IllegalStateException("Another save is active");
        }
        active.attempt = 0;
        active.failure = "";
        active.sessionId = UUID.randomUUID();
        active.session = new Session(server, save, Thread.currentThread());
        try {
            net.neoforged.fml.config.ModConfig.open(server, save);
            active.reloadSession(true);
        } catch (IOException | RuntimeException | Error failure) {
            active.session = null;
            net.neoforged.fml.config.ModConfig.close(server);
            throw failure;
        }
    }

    public static synchronized void close(Object server) {
        if (active == null || active.session == null || active.session.server != server) return;
        active.session = null;
        ReloadSync.clear();
        boolean previous = active.loading.getAndSet(true);
        try { active.restore(NeoForge.EVENT_BUS::post); }
        finally { active.loading.set(previous); net.neoforged.fml.config.ModConfig.close(server); }
    }

    public static void reload() throws IOException {
        var maps = active;
        if (maps != null && maps.loading.get()) throw new IllegalStateException("Server data reload already in progress");
        synchronized (HighwayResourceReload.class) {
            if (!RegistryBootstrap.frozen()) throw new IllegalStateException("Registries not ready");
            active.reloadSession(false);
            active.broadcast();
            if (active.session != null && active.session.server instanceof net.minecraft.server.MinecraftServer server) {
                org.moddedmite.fishloader.builtin.highway.game.commands.CommandBridge.reloadServerCommands(server);
            }
        }
    }

    private long attempt;
    private String failure = "";

    private static synchronized List<String> command(String action, String argument) throws IOException {
        var maps = active;
        if (maps.session == null) throw new IllegalStateException("No active save");
        if (maps.loading.get()) throw new IllegalStateException("Server data reload already in progress");
        var current = maps.local();
        var status = "version=" + current.version + " syncing=" + ReloadSync.count() + " lastFailure=" + maps.failure;
        var lines = new ArrayList<String>();
        switch (action) {
            case "run" -> {
                long start = System.nanoTime();
                var old = current.files;
                long number = ++maps.attempt;
                try { reloadAll(maps.session.server); }
                catch (IOException | RuntimeException e) {
                    maps.failure = String.valueOf(e.getMessage()).replace(maps.session.save.toString(), "<save>");
                    throw new IOException("attempt=" + number + " retained=" + current.version
                            + " ms=" + (System.nanoTime()-start)/1000000 + " " + maps.failure, e);
                }
                var files = new HashSet<>(old.keySet());
                files.addAll(maps.local().files.keySet());
                long changed = files.stream().filter(k -> !Objects.equals(old.get(k), maps.local().files.get(k))).count();
                lines.add("attempt=" + number + " version=" + maps.version() + " ms=" + (System.nanoTime()-start)/1000000
                        + " changed=" + changed + " restart=" + (maps.local().game.report().pendingCount() + maps.local().tables.pendingCount())
                        + " syncing=" + ReloadSync.count());
            }
            case "registries" -> current.tables.tables().values().forEach(table -> lines.add(table.summary()));
            case "packs" -> current.selection.stream().map(HighwayResourceManager.Root::pack).distinct().forEach(lines::add);
            case "listeners" -> lines.addAll(current.listeners.listenerOrder());
            case "explain" -> {
                var parts = argument.split(" +",2);
                if (parts.length != 2) throw new IllegalArgumentException("Expected directory and resource ID");
                var id = Identifier.parse(parts[1]);
                var path = FileToIdConverter.json(parts[0]).idToFile(id);
                current.files.forEach((source, value) -> {
                    if (source.location().equals(path)) lines.add(source + " " + value);
                });
                if ("recipe".equals(parts[0]) && current.listeners.recipeDetails().containsKey(id.toString()))
                    lines.add(current.listeners.recipeDetails().get(id.toString()));
                current.tables.explain(parts[0], id.toString(), lines);
                if (lines.isEmpty()) throw new IllegalArgumentException("Unknown resource " + argument);
            }
            case "dump" -> {
                var file = java.nio.file.Files.createDirectories(Path.of("debug/reload")).resolve("current.json");
                var data = Map.of("version",current.version, "attempt",maps.attempt, "failure",maps.failure,
                        "packs",current.selection.stream().map(HighwayResourceManager.Root::pack).distinct().toList(),
                        "listeners",current.listeners.listenerOrder(),"resources",current.files,
                        "recipeCounts",current.listeners.getRecipeManager().countsByType(),
                        "recipes",current.listeners.recipeDetails(), "registries",current.tables.tables());
                java.nio.file.Files.writeString(file,new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(data));
                lines.add("Wrote " + file);
            }
            default -> throw new IllegalArgumentException(action);
        }
        if (!action.equals("run")) lines.addFirst(status);
        return lines;
    }

    static synchronized void reloadAll(Object owner) throws IOException {
        if (active.session == null || active.session.server != owner) throw new IllegalStateException("Wrong server");
        active.reloadSession(true);
        if (owner instanceof net.minecraft.server.MinecraftServer server) {
            active.broadcast();
            org.moddedmite.fishloader.builtin.highway.game.commands.CommandBridge.reloadServerCommands(server);
        }
    }

    private void broadcast() {
        loading.set(true);
        try { DataMapSender.broadcast(); }
        finally { loading.set(false); }
    }

    private void reloadSession(boolean tags) throws IOException {
        var current = session;
        if (current != null && current.thread != Thread.currentThread())
            throw new IllegalStateException("Expected server thread");
        if (connection != null) throw new IllegalStateException("Cannot reload remote server data locally");
        if (!loading.compareAndSet(false, true)) throw new IllegalStateException("Nested server data reload");
        try {
            var resources = current != null && !tags ? HighwayResourceManager.reopen(local().selection)
                    : HighwayResourceManager.discover(current == null ? null : current.save);
            apply(resources, tags ? DataFiles.conditions(false) : null, DataFiles.conditions(true), null,
                    () -> {
                        if (session != current) throw new IllegalStateException("Save closed during reload");
                    }, NeoForge.EVENT_BUS::post);
        } finally {
            loading.set(false);
        }
    }

    void load(Map<String, List<Path>> roots, ConditionalOps<JsonElement> ops, ConditionDiagnostics report,
              Consumer<DataMapsUpdatedEvent> notify) throws IOException {
        apply(HighwayResourceManager.read(roots, List.of(), null), null, ops, report, () -> {},
                event -> notify.accept((DataMapsUpdatedEvent)event));
    }

    ReloadableServerResources listeners() { return local().listeners; }

    void apply(HighwayResourceManager resources, ConditionalOps<JsonElement> beforeTags, ConditionalOps<JsonElement> ops,
               ConditionDiagnostics report, Runnable validate, Consumer<Event> notify) throws IOException {
        var previous = local();
        var batch = previous == null || beforeTags != null ? new MappedRegistry.DataMaps.Batch() : previous.batch.copy();
        var updates = new ArrayList<Registry.PendingTags<?>>();
        if (beforeTags != null) updates.addAll(TagLoader.loadTagsForExistingRegistries(resources,
                new RegistryAccess.ImmutableRegistryAccess(tagged)));
        var next = storage.prepareMaps(batch, () -> {
            var prior = previous == null ? null : previous.listeners;
            var committed = prior == null ? null : prior.registries();
            var candidate = beforeTags != null
                    ? DatapackRegistries.INSTANCE.load(resources, ops, committed, storage, updates)
                    : committed == null ? lookup : committed;
            var access = access(candidate);
            var conditions = new ReloadConditions(
                    updates, candidate, ops.conditionContext()::isModLoaded);
            try {
                var updated = conditions.registries();
                var context = new ConditionalOps<>(com.mojang.serialization.JsonOps.INSTANCE, updated, conditions);
                var visible = new ArrayList<>(types);
                if (beforeTags != null || prior != null) visible.addAll(dynamicTypes);
                var diagnostics = new DataMapReport(candidate, visible, batch);
                PreparableReloadListener maps = ignored -> stageMaps(resources, context, report, batch, diagnostics,
                        beforeTags == null ? types : visible, candidate);
                ReloadableServerResources listeners;
                if (beforeTags != null) {
                    var defaults = initializers.build(updated);
                    var loader = new DataMapLoader(maps, registries -> {
                        storage.publish(batch);
                        notifyMaps(registries, true, notify);
                    });
                    listeners = ReloadableServerResources.prepare(resources, conditions, loader, notify,
                            updates, access, defaults, prior);
                } else {
                    maps.reload(resources);
                    listeners = prior;
                }
                var projection = listeners == null ? lookup : DatapackRegistries.INSTANCE.projection(lookup, candidate);
                var wire = DataMapSync.encode(projection, networkTypes(projection), batch);
                var game = previous == null ? null : previous.game;
                if (beforeTags != null && game != null) {
                    var generation = game == baseline.game ? null : game.generation();
                    game = HolderSet.Named.withPendingTags(updates,
                            () -> GameData.prepare(resources, report, generation, candidate, listeners));
                }
                if (beforeTags != null && session != null && session.server instanceof net.minecraft.server.MinecraftServer server
                        && server.getConfigurationManager() != null) {
                    for (Object entry : server.getConfigurationManager().playerEntityList) {
                        var handler = ((net.minecraft.ServerPlayer)entry).playerNetServerHandler;
                        if (handler != null && handler.netManager instanceof net.minecraft.TcpConnection && !ReloadSync.supported(handler.netManager))
                            throw new IOException("Connected client lacks reload support");
                    }
                }
                validate.run();
                var tables = previous == null ? DatapackRegistryReport.EMPTY : previous.tables;
                if (beforeTags != null) tables = DatapackRegistries.INSTANCE.report(resources, candidate, tables);
                // A data-map-only update keeps the currently published language table.
                var translations = previous != null && beforeTags == null ? previous.translations
                        : languages == null ? Map.<String, String>of() : languages.loadModLanguages(resources);
                Map<DataFiles.Source, String> files;
                if (beforeTags != null) files = resources.data().report();
                else if (previous == null) files = Map.of();
                else {
                    var converter = FileToIdConverter.json(DataMapLoader.PATH);
                    var refreshed = new HashSet<Identifier>();
                    for (var type : types) refreshed.add(converter.idToFile(DataMapLayers.path(type)));
                    files = resources.data().report(previous.files, converter.prefix(), refreshed::contains);
                }
                return new Snapshot(batch, diagnostics, resources.selection(), previous == null ? 0 : previous.version + 1,
                        changed(updates), listeners, game, session == null || game == null ? null :
                        ReloadWire.encode(sessionId, previous.version + 1, tagged, wire, game, projection, updates), null, tables, translations, files);
            } finally {
                conditions.clear();
            }
        });
        if (previous != local()) throw new IllegalStateException("Stale reload");
        if (previous == null) baseline = next;
        publish(next, beforeTags != null, notify);
    }

    private void stageMaps(HighwayResourceManager resources, ConditionalOps<JsonElement> ops, ConditionDiagnostics report,
                           MappedRegistry.DataMaps.Batch batch, DataMapReport diagnostics,
                           List<DataMapType<?, ?>> selected, HolderLookup.Provider candidate) throws IOException {
        var layers = new TreeMap<Identifier, Layer<?, ?>>();
        for (var type : selected) add(layers, type, candidate);
        for (var stack : resources.data().stacks(DataMapLoader.PATH)) {
            var id = stack.getLast().id();
            if (!layers.containsKey(id) && dynamicTypes.stream().anyMatch(t -> DataMapLayers.path(t).equals(id))) continue;
            for (var file : stack) {
                String origin = file.origin();
                try {
                    var body = file.filter(file.readJson().getAsJsonObject(), ops, report);
                    if (body.isEmpty()) continue;
                    var layer = layers.get(id);
                    if (layer != null) layer.apply(ops, body.get(), change -> diagnostics.record(
                            DataMapSync.name(layer.type()), file.sourcePackId(), origin, change));
                    else if (DataMapLayers.dynamic().stream().noneMatch(t -> DataMapLayers.path(t).equals(id)))
                        System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Unknown data map " + origin);
                } catch (IOException | RuntimeException error) {
                    throw new IOException("Invalid data_maps " + origin + ": " + error.getMessage(), error);
                }
            }
        }
        layers.values().forEach(layer -> layer.stage(batch));
        if (selected.contains(NeoForgeDataMaps.MONSTER_ROOM_MOBS))
            DungeonMobs.validate(batch.get(NeoForgeDataMaps.MONSTER_ROOM_MOBS));
    }

    void restore(Consumer<Event> notify) {
        restoreTags();
        NativeItemDefaults.restoreDefaults();
        publish(baseline, false, notify);
    }

    private void publish(Snapshot next, boolean tags, Consumer<Event> notify) {
        // Publish the new resources first. The tag event's retained listener installs their data maps.
        var publishedMaps = !tags ? next.batch
                : local() == null ? new MappedRegistry.DataMaps.Batch() : local().batch;
        if (next.game == null) storage.publish(publishedMaps, next);
        else {
            var previous = local().game.recipes();
            NativeRecipes.switchTo(previous, next.game.recipes(), () -> storage.publish(publishedMaps, next));
            if (session != null && previous.nativeRecipes() != next.game.recipes().nativeRecipes()) CraftingPacks.refresh(session.server);
        }
        if (languages != null && (tags || next == baseline)) languages.publish(next.translations);
        var current = next.listeners == null ? lookup : next.listeners.registries();
        if (tags) next.listeners.updateComponentsAndStaticRegistryTags();
        else notifyMaps(current, false, notify);
    }

    private void notifyMaps(HolderLookup.Provider current, boolean tags, Consumer<Event> notify) {
        var updated = new LinkedHashSet<Registry<?>>(registries.values());
        if (tags)
            for (var type : dynamicTypes) updated.add(current.registryOrThrow(type.registryKey()));
        for (var registry : updated)
            notify.accept(new DataMapsUpdatedEvent(current, registry, DataMapsUpdatedEvent.UpdateCause.SERVER_RELOAD));
    }

    private static void post(Consumer<Event> notify, Event event) {
        try { notify.accept(event); }
        catch (RuntimeException ex) {
            System.getLogger("fish-highway").log(System.Logger.Level.ERROR, "After server data commit: " + event, ex);
        }
    }

    private <R, T> void add(Map<Identifier, Layer<?, ?>> layers, DataMapType<R, T> type, HolderLookup.Provider candidate) {
        var path = DataMapLayers.path(type);
        var registry = (MappedRegistry<R>) candidate.registryOrThrow(type.registryKey());
        var layer = new Layer<>(registry, type);
        if ((type == NeoForgeDataMaps.FLAMMABLE || type == NeoForgeDataMaps.FLUID_TEMPERATURES)
                && type instanceof AdvancedDataMapType<R,T,?> builtin)
            builtin.getClientDefaults().accept(layer::seed);
        if (layers.putIfAbsent(path, layer) != null)
            throw new IllegalArgumentException("Ambiguous data map path " + path);
    }
}

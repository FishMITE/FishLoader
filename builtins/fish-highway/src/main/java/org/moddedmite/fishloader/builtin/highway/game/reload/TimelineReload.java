package org.moddedmite.fishloader.builtin.highway.game.reload;

import java.util.*;
import net.minecraft.World;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.attribute.*;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.timeline.Timeline;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionClockManager;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.NativeEnvironment;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;

/** Per-world binding. Never retain a holder from a previous registry in a new sampler. */
public final class TimelineReload {
    public interface Access { TimelineReload highway$timelines(); }

    private final World level;
    private final DimensionClockManager clocks;
    private List<Identifier> keys = List.of();
    private TagKey<Timeline> tag;
    private EnvironmentAttributeMap baseAttributes = EnvironmentAttributeMap.EMPTY;
    private Registry<Timeline> registry;
    private Registry<Biome> biomeRegistry;
    private BiomeRules biomes;
    private boolean weather;
    private long tick;
    private EnvironmentAttributeSystem system;
    private final Set<EnvironmentAttribute<?>> configured = new HashSet<>();

    private Set<Identifier> activeClocks = Set.of();
    private long revision;

    public TimelineReload(World level) {
        this.level = level;
        clocks = new DimensionClockManager(level);
        if (level.provider instanceof Dimensions.Provider custom) {
            var type = custom.dimensionType();
            if (type != null) {
                baseAttributes = type.attributes();
                tag = type.timelines().left().orElse(null);
                keys = type.timelines().right().orElse(List.of());
                type.defaultClock().ifPresent(clocks::setDefaultClock);
                weather = type.hasSkyLight() && !type.hasCeiling();
            }
        } else if (level.isOverworld()) {
            nativeLayers(NativeEnvironment.OVERWORLD, "in_overworld");
            weather = true;
        } else if (level.isTheNether()) {
            nativeLayers(NativeEnvironment.NETHER, "in_nether");
        } else if (level.isTheEnd()) {
            nativeLayers(NativeEnvironment.END, "in_end");
        }
    }

    private void nativeLayers(EnvironmentAttributeMap map, String name) {
        baseAttributes = map;
        tag = TagKey.create(Registries.TIMELINE, Identifier.withDefaultNamespace(name));
    }

    public boolean configured(EnvironmentAttribute<?> key) {
        return configured.contains(key);
    }

    public void bind(List<Identifier> timelines) {
        if (level.isRemote) throw new IllegalStateException("Server controls timeline selection");
        var replacement = List.copyOf(timelines);
        var snapshot = HighwayResourceReload.currentRegistries().registryOrThrow(Registries.TIMELINE);
        for (var id : replacement) {
            if (snapshot.get(id).isEmpty()) throw new IllegalArgumentException("Unknown timeline " + id);
        }
        tag = null;
        keys = replacement;
        system = null;
    }

    // Absence must preserve host rules. In particular a biome in another dimension
    // registering an attribute must not turn its default into a global override.
    public <T> T overrideAt(EnvironmentAttribute<T> key, int x, int y, int z, T fallback) {
        var env = get();
        if (!configured(key) && (!env.hasLayer(key) || !attributesAt(x,y,z).contains(key))) return fallback;
        return env.getValue(key, new net.minecraft.core.BlockPos(x,y,z));
    }

    public EnvironmentAttributeMap attributesAt(int x, int y, int z) {
        if (!level.isRemote) return biomes == null ? EnvironmentAttributeMap.EMPTY
                : biomes.attributesAt(level, net.minecraft.Vec3.createVectorHelper(x, y, z));
        if (biomeRegistry == null || !level.blockExists(x, y, z)) return EnvironmentAttributeMap.EMPTY;
        var id = level.provider instanceof Dimensions.Provider
                ? Dimensions.getBiome(level, x, y, z).orElse(null)
                : BiomeRules.idOf(level.getBiomeGenForCoords(x, z));
        if (id == null) return EnvironmentAttributeMap.EMPTY;
        var biome = biomeRegistry.get(id);
        return biome.isEmpty() ? EnvironmentAttributeMap.EMPTY : biome.get().value().getAttributes();
    }

    private <T> void addBiomeLayer(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<T> key) {
        if (!key.isPositional() || level.isRemote && !key.isSyncable()) return;
        builder.addPositionalLayer(key, (base, pos, weights) ->
                weights != null && key.isSpatiallyInterpolated() ? weights.applyAttributeLayer(key, base)
                : attributesAt((int)Math.floor(pos.xCoord), (int)Math.floor(pos.yCoord),
                        (int)Math.floor(pos.zCoord)).applyModifier(key, base));
    }

    private void rebuild(Registry<Timeline> snapshot, Registry<Biome> biomeSnapshot, BiomeRules rules) {
        configured.clear();
        configured.addAll(baseAttributes.keySet());
        var builder = EnvironmentAttributeSystem.builder();
        builder.addConstantLayer(level.isRemote ? baseAttributes.filterSyncable() : baseAttributes);
        if (rules != null) {
            for (var key : rules.attributeKeys()) addBiomeLayer(builder, key);
        } else if (level.isRemote && biomeSnapshot != null) {
            var attributes = new HashSet<EnvironmentAttribute<?>>();
            biomeSnapshot.stream().forEach(b -> attributes.addAll(b.getAttributes().keySet()));
            for (var key : attributes) addBiomeLayer(builder, key);
        }
        // Mods may read clocks directly even when no selected timeline references them.
        activeClocks = HighwayResourceReload.currentRegistries().lookupRegistry(Registries.WORLD_CLOCK)
                .map(r -> Set.copyOf(r.keySet())).orElse(Set.of());
        if (snapshot != null) {
            if (tag != null) keys = snapshot.get(tag).stream().flatMap(set -> set.stream())
                    .map(holder -> holder.unwrapKey().orElseThrow().identifier()).toList();
            for (var id : keys) {
                var holder = snapshot.get(id);
                if (holder.isEmpty()) continue;
                var timeline = holder.get().value();
                if (level.isRemote) timeline = timeline.filterSyncableTracks();
                configured.addAll(timeline.attributes());
                builder.addTimelineLayer(net.minecraft.core.Holder.direct(timeline), clocks);
            }
        }
        if (weather) WeatherAttributes.addBuiltinLayers(builder, WeatherAttributes.WeatherAccess.from(level), level.isRemote);
        system = builder.build();
        registry = snapshot;
        biomeRegistry = biomeSnapshot;
        biomes = rules;
        revision++;
    }

    public void bindClock(Identifier id, ClockInstance clock) {
        if (level.isRemote) throw new IllegalStateException("Server controls world clocks");
        clocks.bind(id, clock);
        if (system != null) system.invalidateTickCache();
        revision++;
    }

    public EnvironmentAttributeSystem get() {
        var lookup = HighwayResourceReload.currentRegistries();
        var snapshot = lookup.lookupRegistry(Registries.TIMELINE).orElse(null);
        var biomeSnapshot = lookup.lookupRegistry(Registries.BIOME).orElse(null);
        var game = level.isRemote ? null : HighwayResourceReload.game();
        var rules = game == null ? null : game.biomes();
        if (system == null || biomes != rules || snapshot != registry || biomeSnapshot != biomeRegistry)
            rebuild(snapshot, biomeSnapshot, rules);
        advanceTick();
        return system;
    }

    public void advanceTick() {
        if (system == null) return;
        long now = level.getTotalWorldTime();
        if (tick != now) {
            tick = now;
            system.invalidateTickCache();
        }
    }

    public ClockManager clockManager() { return clocks; }
    public long revision() { get(); return revision; }
    public EnvironmentAttributeMap baseAttributes() { return baseAttributes; }
    public boolean weather() { return weather; }
    public List<Identifier> timelines() { return keys; }
    public Set<Identifier> activeClocks() { return activeClocks; }
    public ClockInstance clock(Identifier key) { return clocks.getInstance(key); }

    public void receive(EnvironmentAttributeMap base, List<Identifier> ids, boolean weather, Map<Identifier, ClockInstance> updates) {
        if (!level.isRemote) throw new IllegalStateException("Cannot install remote environment on server");
        clocks.replace(updates);
        if (base != null) {
            tag = null;
            baseAttributes = base;
            keys = List.copyOf(ids);
            this.weather = weather;
            system = null;
        } else if (system != null) system.invalidateTickCache();
    }
}

package org.moddedmite.fishloader.builtin.highway.game;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagFile;
import net.neoforged.neoforge.common.world.BiomeModifier;
import org.moddedmite.fishloader.builtin.highway.api.BiomeEdits;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

/** Compile once per biome identity. Never mutate the R196 biome singleton. */
public final class BiomeRules {
    private final ModifierPacks.Snapshot snapshot;
    private final Map<Identifier, Set<Identifier>> tags = new HashMap<>();
    private final Map<Identifier, Changes> compiled = new ConcurrentHashMap<>();
    private final Map<BiomeGenBase,Identifier> legacy = new IdentityHashMap<>();
    private final Map<BiomeGenBase,List<NativeOre>> ores = new IdentityHashMap<>();
    private static volatile BiomeRules active;

    static boolean matchesTag(Identifier tag, Identifier target) {
        var rules = active;
        return rules != null && rules.tags.getOrDefault(tag,Set.of()).contains(target);
    }

    static void install(ModifierPacks.Snapshot snapshot) throws IOException {
        if (snapshot.biomes().isEmpty()) return;
        var rules = new BiomeRules(snapshot);
        active = rules;
        BiomeEdits.bind(id -> rules.changes(id).plan, rules::spawns);
    }

    private BiomeRules(ModifierPacks.Snapshot snapshot) throws IOException {
        this.snapshot = snapshot;
        var bases = List.of(BiomeGenBase.ocean, BiomeGenBase.plains, BiomeGenBase.desert, BiomeGenBase.extremeHills,
                BiomeGenBase.forest, BiomeGenBase.taiga, BiomeGenBase.swampland, BiomeGenBase.river,
                BiomeGenBase.frozenOcean, BiomeGenBase.frozenRiver, BiomeGenBase.icePlains, BiomeGenBase.iceMountains,
                BiomeGenBase.beach, BiomeGenBase.desertHills, BiomeGenBase.forestHills, BiomeGenBase.taigaHills,
                BiomeGenBase.extremeHillsEdge, BiomeGenBase.jungle, BiomeGenBase.jungleHills,
                BiomeGenBase.desertRiver, BiomeGenBase.jungleRiver, BiomeGenBase.swampRiver);
        var names = ("ocean plains desert windswept_hills forest taiga swamp river frozen_ocean frozen_river " +
                "snowy_plains ice_mountains beach desert_hills forest_hills taiga_hills extreme_hills_edge " +
                "jungle jungle_hills mite:desert_river mite:jungle_river mite:swamp_river").split(" ");
        var files = new HashMap<Identifier,List<TagFile.TagEntry>>();
        var overworld = new ArrayList<TagFile.TagEntry>();
        for (int i = 0; i < bases.size(); i++) {
            var id = Identifier.parse(names[i]);
            legacy.put(bases.get(i), id);
            overworld.add(new TagFile.TagEntry(id,false,true));
        }
        files.put(Identifier.parse("is_overworld"), overworld);
        tags.putAll(WorldgenTags.load("biome", files));
        var requests = new IdentityHashMap<BiomeGenBase,Set<Identifier>>();
        legacy.forEach((biome, id) -> {
            var selected = new LinkedHashSet<Identifier>();
            for (var edit : changes(id).plan.features()) {
                if (edit.step() != BiomeEdits.STEPS.indexOf("underground_ores")) continue;
                if (edit.add()) selected.add(edit.id());
                else selected.remove(edit.id());
            }
            if (!selected.isEmpty()) requests.put(biome, selected);
        });
        if (!requests.isEmpty()) {
            var loader = new NativeOre.Loader();
            requests.forEach((biome, ids) -> ores.put(biome, ids.stream().map(loader::get).toList()));
        }
    }

    private record Spawn(Class<?> type, int weight, int min, int max) {}
    private record Changes(BiomeEdits.Plan plan, List<Spawn> spawns) {}
    private final class Builder implements BiomeModifier.Builder {
        final Identifier biome;
        final List<BiomeEdits.Edit> features = new ArrayList<>(), carvers = new ArrayList<>();
        final List<Spawn> spawns = new ArrayList<>();
        String origin;
        Builder(Identifier biome) { this.biome = biome; }
        public boolean inTag(Identifier tag) {
            if (!tags.containsKey(tag)) throw new IllegalArgumentException("Missing biome tag " + tag);
            return tags.get(tag).contains(biome);
        }
        public void addFeature(Identifier step, Identifier feature) { feature(step, feature, true); }
        public void removeFeature(Identifier step, Identifier feature) { feature(step, feature, false); }
        private void feature(Identifier step, Identifier feature, boolean add) {
            int index = BiomeEdits.STEPS.indexOf(step.getPath());
            if (index < 0 || !step.getNamespace().equals("minecraft")) throw new IllegalArgumentException("Unknown step " + step);
            features.add(new BiomeEdits.Edit(index,feature,add,origin));
        }
        public void addCarver(Identifier id) { carvers.add(new BiomeEdits.Edit(0,id,true,origin)); }
        public void removeCarver(Identifier id) { carvers.add(new BiomeEdits.Edit(0,id,false,origin)); }
        public void addSpawn(Identifier id, int weight, int min, int max) {
            if (weight < 1 || min < 1 || max < min || max > 128) throw new IllegalArgumentException("Invalid spawn " + id);
            spawns.add(new Spawn(entity(id),weight,min,max));
        }
        public void removeSpawn(Identifier id) { spawns.add(new Spawn(entity(id),0,0,0)); }
    }

    static Class<?> entity(Identifier id) {
        var type = ENTITY_TYPE.getValueOrThrow(id);
        Class<?> clazz = type.implementation();
        if (clazz == null) clazz = EntityList.getClassFromID(EntityBindings.runtimeId(type));
        if (clazz == null || !EntityLiving.class.isAssignableFrom(clazz))
            throw new IllegalArgumentException("Not a living mob " + id);
        return clazz;
    }

    private Changes changes(Identifier id) {
        return compiled.computeIfAbsent(id, key -> {
            var builder = new Builder(key);
            for (var phase : BiomeModifier.Phase.values()) for (var entry : snapshot.biomes()) {
                builder.origin = entry.origin();
                try { entry.value().modify(key, phase, builder); }
                catch (RuntimeException e) { throw new IllegalArgumentException(entry.origin() + " biome " + key, e); }
            }
            return new Changes(new BiomeEdits.Plan(builder.features, builder.carvers), List.copyOf(builder.spawns));
        });
    }

    private List<?> spawns(Identifier id, Class<?> category, List<?> original) {
        var edits = changes(id).spawns;
        if (edits.isEmpty() || original == null) return original;
        var list = new ArrayList<Object>(original);
        for (var edit : edits) {
            if (edit.weight == 0) list.removeIf(e -> e instanceof SpawnListEntry s && s.entityClass == edit.type);
            else if (category.isAssignableFrom(edit.type))
                list.add(new SpawnListEntry(edit.type,edit.weight,edit.min,edit.max));
        }
        return list;
    }

    public static List<?> nativeSpawns(BiomeGenBase biome, EnumCreatureType type, List<?> original) {
        var rules = active;
        var id = rules == null ? null : rules.legacy.get(biome);
        return id == null ? original : rules.spawns(id, type.getCreatureClass(), original);
    }

    public static void decorate(BiomeGenBase biome, World world, int x, int z) {
        var rules = active;
        if (rules == null || rules.ores.isEmpty() || world.isRemote || world.getDimensionId() != 0) return;
        for (var ore : rules.ores.getOrDefault(biome, List.of())) ore.place(world,x,z);
    }
}

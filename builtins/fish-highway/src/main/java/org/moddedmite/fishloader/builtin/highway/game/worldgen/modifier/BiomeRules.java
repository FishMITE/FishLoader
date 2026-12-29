package org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier;

import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierPacks;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.*;
import net.neoforged.neoforge.common.world.BiomeModifiers.SpawnCost;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagFile;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

/** Compile once per biome identity. Never mutate the R196 biome singleton. */
public final class BiomeRules {
    private final ModifierPacks.Snapshot snapshot;
    private final Map<Identifier, Set<Identifier>> tags = new HashMap<>();
    private final Map<Identifier, Changes> compiled = new ConcurrentHashMap<>();
    private final Map<BiomeGenBase,Identifier> legacy = new IdentityHashMap<>();
    private final Map<BiomeGenBase,List<NativeOre>> ores = new IdentityHashMap<>();
    private static BiomeRules active() {
        var game = HighwayResourceReload.game();
        return game == null ? null : game.biomes();
    }

    private static final Map<BiomeGenBase, Identifier> LEGACY_IDS = createLegacyIds();
    private static Map<BiomeGenBase, Identifier> createLegacyIds() {
        var map = new IdentityHashMap<BiomeGenBase, Identifier>();
        legacyBiomes().forEach((id, biome) -> map.put(biome, id));
        return Collections.unmodifiableMap(map);
    }

    public static Identifier idOf(BiomeGenBase biome) {
        if (biome == null) return null;
        var mapped = LEGACY_IDS.get(biome);
        if (mapped != null) return mapped;
        return biome.biomeName == null ? null
                : Identifier.tryParse("minecraft:" + biome.biomeName.toLowerCase(java.util.Locale.ROOT).replace(' ', '_'));
    }

    public static boolean matchesTag(Identifier tag, Identifier target) {
        var rules = active();
        return rules != null && rules.tags.getOrDefault(tag,Set.of()).contains(target);
    }

    public static void bind() {
        BiomeEdits.bind(id -> HighwayResourceReload.game().generation().changes(id).plan,
                (id, category, base) -> active().spawns(id, category, base));
    }

    /** Stable names for R196 biome projections in saved dimension definitions. */
    public static Map<Identifier,BiomeGenBase> legacyBiomes() {
        var bases = List.of(BiomeGenBase.ocean, BiomeGenBase.plains, BiomeGenBase.desert, BiomeGenBase.extremeHills,
                BiomeGenBase.forest, BiomeGenBase.taiga, BiomeGenBase.swampland, BiomeGenBase.river,
                BiomeGenBase.frozenOcean, BiomeGenBase.frozenRiver, BiomeGenBase.icePlains, BiomeGenBase.iceMountains,
                BiomeGenBase.beach, BiomeGenBase.desertHills, BiomeGenBase.forestHills, BiomeGenBase.taigaHills,
                BiomeGenBase.extremeHillsEdge, BiomeGenBase.jungle, BiomeGenBase.jungleHills,
                BiomeGenBase.desertRiver, BiomeGenBase.jungleRiver, BiomeGenBase.swampRiver);
        var names = ("ocean plains desert windswept_hills forest taiga swamp river frozen_ocean frozen_river " +
                "snowy_plains ice_mountains beach desert_hills forest_hills taiga_hills extreme_hills_edge " +
                "jungle jungle_hills mite:desert_river mite:jungle_river mite:swamp_river").split(" ");
        var result = new LinkedHashMap<Identifier,BiomeGenBase>();
        for (int i=0;i<bases.size();i++) result.put(Identifier.parse(names[i]),bases.get(i));
        return Collections.unmodifiableMap(result);
    }

    public BiomeRules(ModifierPacks.Snapshot snapshot, HighwayResourceManager resources) throws IOException {
        this.snapshot = snapshot;
        var files = new HashMap<Identifier,List<TagFile.TagEntry>>();
        var overworld = new ArrayList<TagFile.TagEntry>();
        legacyBiomes().forEach((id,biome) -> {
            legacy.put(biome,id);
            overworld.add(new TagFile.TagEntry(id,false,true));
        });
        files.put(Identifier.parse("is_overworld"), overworld);
        tags.putAll(WorldgenTags.load(resources, "biome", files));
        // Validate non-native selectors too, before a dimension asks for its first spawn list.
        for (var entry : snapshot.biomes()) {
            var selectors = switch (entry.value()) {
                case BiomeModifiers.Rule rule -> rule.biomes();
                case BiomeModifiers.SpawnCosts rule -> rule.biomes();
                default -> List.<BiomeModifiers.Target>of();
            };
            for (var target : selectors) {
                if (!target.tag()) changes(target.id());
                else if (tags.containsKey(target.id())) tags.get(target.id()).forEach(this::changes);
                else throw new IllegalArgumentException(entry.origin() + " missing biome tag " + target.id());
            }
        }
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
            var loader = new NativeOre.Loader(resources);
            requests.forEach((biome, ids) -> ores.put(biome, ids.stream().map(loader::get).toList()));
        }
    }

    public record Pending(String biome, String kind, String target, Set<String> origins) {
        public boolean mentions(Identifier id) {
            String path = "data/" + id.getNamespace() + "/fish/biome_modifier/" + id.getPath() + ".json";
            return biome.equals(id.toString()) || target.equals(id.toString())
                    || origins.stream().anyMatch(origin -> origin.endsWith(path));
        }

        public String summary() { return "requires_world_restart " + biome + " " + kind + " " + target; }
    }

    public List<Pending> pendingGeneration(BiomeRules fixed) {
        if (fixed == this) return List.of();
        var pending = new ArrayList<Pending>();
        var ids = new TreeSet<>(compiled.keySet());
        ids.addAll(fixed.compiled.keySet());
        var empty = new Changes(new BiomeEdits.Plan(List.of(), List.of()), List.of(), Map.of());
        for (var id : ids) {
            var before = fixed.compiled.getOrDefault(id, empty).plan;
            var after = changes(id).plan;
            compare(pending, id, "feature", before.features(), after.features());
            compare(pending, id, "carver", before.carvers(), after.carvers());
        }
        legacy.forEach((biome, id) -> {
            var old = fixed.ores.getOrDefault(biome, List.of());
            var next = ores.getOrDefault(biome, List.of());
            for (var ore : next) if (!old.contains(ore))
                pending.add(new Pending(id.toString(), "ore", ore.id().toString(), Set.of()));
        });
        pending.sort(Comparator.comparing(Pending::summary));
        return List.copyOf(pending);
    }

    private static void compare(List<Pending> pending, Identifier biome, String kind,
                                List<BiomeEdits.Edit> old, List<BiomeEdits.Edit> next) {
        if (old.equals(next)) return;
        var changed = new TreeMap<Identifier,Set<String>>();
        for (int i = 0; i < Math.max(old.size(), next.size()); i++) {
            if (i < old.size() && i < next.size() && old.get(i).equals(next.get(i))) continue;
            for (var edits : List.of(old, next)) if (i < edits.size()) {
                var edit = edits.get(i);
                changed.computeIfAbsent(edit.id(), ignored -> new TreeSet<>()).add(edit.origin());
            }
        }
        changed.forEach((id, origins) -> pending.add(new Pending(biome.toString(), kind, id.toString(), origins)));
    }

    private record Spawn(Class<?> type, int weight, int min, int max) {}
    private record Changes(BiomeEdits.Plan plan, List<Spawn> spawns, Map<Class<?>, SpawnCost> costs) {}
    private final class Builder implements BiomeModifier.Builder {
        final Identifier biome;
        final List<BiomeEdits.Edit> features = new ArrayList<>(), carvers = new ArrayList<>();
        final List<Spawn> spawns = new ArrayList<>();
        final Map<Class<?>, SpawnCost> costs = new HashMap<>();
        public void addSpawnCost(Identifier id, double charge, double energyBudget) {
            costs.put(entity(id), new SpawnCost(charge, energyBudget));
        }
        public void removeSpawnCost(Identifier id) { costs.remove(entity(id)); }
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
            return new Changes(new BiomeEdits.Plan(builder.features, builder.carvers), List.copyOf(builder.spawns), Map.copyOf(builder.costs));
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
        var rules = active();
        var id = rules == null ? null : rules.legacy.get(biome);
        return id == null ? original : rules.spawns(id, type.getCreatureClass(), original);
    }

    public static void decorate(BiomeGenBase biome, World world, int x, int z) {
        var game = HighwayResourceReload.game();
        var rules = game == null ? null : game.generation();
        if (rules == null || rules.ores.isEmpty() || world.isRemote || world.getDimensionId() != 0) return;
        for (var ore : rules.ores.getOrDefault(biome, List.of())) ore.place(world,x,z);
    }

    private SpawnCost cost(World world, Class<?> type, int x, int y, int z) {
        var id = Dimensions.getBiome(world, x, y, z).orElseGet(() -> legacy.get(world.getBiomeGenForCoords(x, z)));
        return id == null ? null : changes(id).costs.get(type);
    }

    // Evaluate after the native placement checks. Mobs accepted earlier in this pack
    // are already visible in loadedEntityList, including mobs across biome borders.
    public static boolean allowsSpawn(EntityLiving candidate) {
        var rules = active();
        if (rules == null || rules.snapshot.biomes().isEmpty()) return true;
        World world = candidate.worldObj;
        int x = (int)Math.floor(candidate.posX), y = (int)Math.floor(candidate.posY), z = (int)Math.floor(candidate.posZ);
        var cost = rules.cost(world, candidate.getClass(), x, y, z);
        if (cost == null || cost.charge() == 0) return true;
        double potential = 0;
        for (Object entry : world.loadedEntityList) {
            if (!(entry instanceof EntityLiving mob) || mob == candidate || mob.isDead || mob.isNoDespawnRequired()) continue;
            int mx = (int)Math.floor(mob.posX), my = (int)Math.floor(mob.posY), mz = (int)Math.floor(mob.posZ);
            var source = rules.cost(world, mob.getClass(), mx, my, mz);
            if (source == null || source.charge() == 0) continue;
            double dx = (double)mx - x, dy = (double)my - y, dz = (double)mz - z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance == 0) return false;
            potential += source.charge() / distance;
            if (potential * cost.charge() > cost.energyBudget()) return false;
        }
        return true;
    }
}

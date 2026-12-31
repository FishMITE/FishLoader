package org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.OverworldBiomes;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import net.minecraft.core.Holder;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import org.moddedmite.fishloader.builtin.highway.game.mixin.runtime.SpawnWeightAccessor;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.modifier.MobSpawnSettingsModifier;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.common.extensions.ILevelExtension;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import java.io.*;
import java.util.*;
import net.minecraft.*;
import net.minecraft.world.level.biome.MobSpawnSettings.MobSpawnCost;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.BiomeEdits;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;

/** Compile once per biome identity. Never mutate the R196 biome singleton. */
public final class BiomeRules {
    private final Registry<Biome> registry;
    private final Map<Identifier, BiomeEdits.Plan> compiled = new HashMap<>();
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
        var custom = OverworldBiomes.idOf(biome);
        if (custom != null) return custom;
        return biome.biomeName == null ? null
                : Identifier.tryParse("minecraft:" + biome.biomeName.toLowerCase(java.util.Locale.ROOT).replace(' ', '_'));
    }

    public static boolean matchesTag(Identifier tag, Identifier target) {
        var rules = active();
        return rules != null && rules.registry.get(target).filter(holder -> holder.is(TagKey.create(Registries.BIOME, tag))).isPresent();
    }

    public static void bind() {
        BiomeEdits.bind(id -> HighwayResourceReload.game().generation().changes(id));
    }

    /** Stable names for R196 biome projections in saved dimension definitions. */
    public static Map<Identifier,BiomeGenBase> legacyBiomes() {
        var bases = List.of(BiomeGenBase.ocean, BiomeGenBase.plains, BiomeGenBase.desert, BiomeGenBase.extremeHills,
                BiomeGenBase.forest, BiomeGenBase.taiga, BiomeGenBase.swampland, BiomeGenBase.river,
                BiomeGenBase.frozenOcean, BiomeGenBase.frozenRiver, BiomeGenBase.icePlains, BiomeGenBase.iceMountains,
                BiomeGenBase.beach, BiomeGenBase.desertHills, BiomeGenBase.forestHills, BiomeGenBase.taigaHills,
                BiomeGenBase.extremeHillsEdge, BiomeGenBase.jungle, BiomeGenBase.jungleHills,
                BiomeGenBase.desertRiver, BiomeGenBase.jungleRiver, BiomeGenBase.swampRiver);
        var names = org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager.OVERWORLD_BIOMES;
        var result = new LinkedHashMap<Identifier,BiomeGenBase>();
        for (int i=0;i<bases.size();i++) result.put(Identifier.parse(names.get(i)),bases.get(i));
        result.putAll(OverworldBiomes.registered());
        return Collections.unmodifiableMap(result);
    }

    public BiomeRules(HighwayResourceManager resources, RegistryAccess access) throws IOException {
        legacyBiomes().forEach((id, biome) -> legacy.put(biome, id));
        this.registry = access.registryOrThrow(Registries.BIOME);
        var modifierRegistry = access.registryOrThrow(NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        var modifiers = modifierRegistry.stream().toList();
        for (var holder : registry.listElements().toList()) {
            var id = holder.key().identifier();
            var info = holder.value().modifiableBiomeInfo();
            info.applyBiomeModifiers(holder, modifiers, access);
            var attributes = info.get().attributes();
            var key = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
            if (attributes.contains(key)) {
                try {
                    validateSpawns(attributes.applyModifier(key, key.defaultValue()));
                } catch (IllegalArgumentException error) {
                    throw new IllegalArgumentException("Invalid spawn settings for " + id, error);
                }
            }
            compiled.put(id, generationPlan(holder, modifierRegistry, info.getOriginalBiomeInfo().generationSettings(), info.get().generationSettings()));
        }
        var requests = new IdentityHashMap<BiomeGenBase,Set<Identifier>>();
        legacy.forEach((biome, id) -> {
            var selected = new LinkedHashSet<Identifier>();
            for (var edit : changes(id).features()) {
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
            String path = "data/" + id.getNamespace() + "/neoforge/biome_modifier/" + id.getPath() + ".json";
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
        for (var id : ids) {
            var before = fixed.changes(id);
            var after = changes(id);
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

    public static void validateSpawns(MobSpawnSettings settings) {
        for (var category : settings.definedCategories()) {
            switch (category) {
                case MONSTER, CREATURE, AMBIENT, WATER_CREATURE -> {
                    for (var spawn : settings.getMobsToSpawn(category).unwrap()) validateSpawn(spawn);
                }
                default -> {
                    if (!settings.getMobsToSpawn(category).isEmpty())
                        throw new IllegalArgumentException("No R196 spawn category for " + category);
                }
            }
        }
    }

    private static Class<?> validateSpawn(Weighted<SpawnerData> spawn) {
        var data = spawn.value();
        var count = data.count();
        // R196 SpawnListEntry samples an inclusive uniform range. Never flatten a different distribution.
        if (!(count instanceof net.minecraft.util.valueproviders.ConstantInt
                || count instanceof net.minecraft.util.valueproviders.UniformInt)) {
            throw new IllegalArgumentException("Unsupported R196 spawn count distribution " + count);
        }
        var id = ENTITY_TYPE.getKey(data.type());
        if (count.minInclusive() < 1 || count.maxInclusive() < count.minInclusive() || count.maxInclusive() > 128)
            throw new IllegalArgumentException("Invalid R196 spawn count for " + id + ": " + count);
        var type = data.type();
        Class<?> clazz = type.implementation();
        if (clazz == null) clazz = EntityList.getClassFromID(EntityBindings.runtimeId(type));
        if (clazz == null || !EntityLiving.class.isAssignableFrom(clazz))
            throw new IllegalArgumentException("Not a living mob " + id);
        return clazz;
    }

    private static final BiomeEdits.Plan EMPTY = new BiomeEdits.Plan(List.of(), List.of());

    private BiomeEdits.Plan changes(Identifier id) {
        return compiled.getOrDefault(id, EMPTY);
    }

    // R196 saves dimension generation independently from live biome data. Only named entries
    // can cross that boundary. Compare the applied result so custom modifiers run just once.
    private static BiomeEdits.Plan generationPlan(Holder.Reference<Biome> biome, Registry<BiomeModifier> modifiers,
                                                  BiomeGenerationSettings before, BiomeGenerationSettings after) {
        var id = biome.key().identifier();
        var features = new ArrayList<BiomeEdits.Edit>();
        var carvers = new ArrayList<BiomeEdits.Edit>();
        for (int i = 0; i < Math.max(before.features().size(), after.features().size()); i++) {
            diff(id, i, i < before.features().size() ? before.features().get(i) : List.of(),
                    i < after.features().size() ? after.features().get(i) : List.of(), features);
        }
        diff(id, 0, before.getCarvers(), after.getCarvers(), carvers);
        if (features.isEmpty() && carvers.isEmpty()) return EMPTY;
        for (var modifier : modifiers.listElements().toList()) {
            var key = modifier.key().identifier();
            var path = "data/" + key.getNamespace() + "/neoforge/biome_modifier/" + key.getPath() + ".json";
            switch (modifier.value()) {
                case BiomeModifiers.AddFeaturesBiomeModifier rule when rule.biomes().contains(biome) ->
                        source(features, rule.features(), Set.of(rule.step()), true, path);
                case BiomeModifiers.RemoveFeaturesBiomeModifier rule when rule.biomes().contains(biome) ->
                        source(features, rule.features(), rule.steps(), false, path);
                case BiomeModifiers.AddCarversBiomeModifier rule when rule.biomes().contains(biome) ->
                        source(carvers, rule.carvers(), Set.of(), true, path);
                case BiomeModifiers.RemoveCarversBiomeModifier rule when rule.biomes().contains(biome) ->
                        source(carvers, rule.carvers(), Set.of(), false, path);
                default -> {}
            }
        }
        return new BiomeEdits.Plan(features, carvers);
    }

    private static void source(List<BiomeEdits.Edit> edits, net.minecraft.core.HolderSet<?> targets,
                               Set<GenerationStep.Decoration> steps, boolean add, String path) {
        edits.replaceAll(edit -> edit.add() == add && (steps.isEmpty() || steps.contains(GenerationStep.Decoration.values()[edit.step()]))
                && targets.stream().anyMatch(target -> target.is(edit.id()))
                ? new BiomeEdits.Edit(edit.step(), edit.id(), add, path) : edit);
    }

    private static void diff(Identifier biome, int step, Iterable<? extends Holder<?>> before,
                             Iterable<? extends Holder<?>> after, List<BiomeEdits.Edit> edits) {
        var remaining = new ArrayList<Holder<?>>();
        before.forEach(remaining::add);
        for (var holder : after) if (!remaining.remove(holder)) recordEdit(biome, step, holder, true, edits);
        for (var holder : remaining) recordEdit(biome, step, holder, false, edits);
    }

    private static void recordEdit(Identifier biome, int step, Holder<?> holder, boolean add, List<BiomeEdits.Edit> edits) {
        var key = holder.unwrapKey().orElseThrow(() -> new IllegalArgumentException(
                "Cannot save inline generation edit for R196 biome " + biome));
        edits.add(new BiomeEdits.Edit(step, key.identifier(), add, "worldgen/biome/" + biome));
    }

    private static MobCategory category(EnumCreatureType type) {
        return switch (type) {
            case monster -> MobCategory.MONSTER;
            case animal -> MobCategory.CREATURE;
            case aquatic -> MobCategory.WATER_CREATURE;
            case ambient -> MobCategory.AMBIENT;
        };
    }

    static void addNativeEntries(MobSpawnSettings.Builder builder, MobCategory category, List<?> entries) {
        for (var value : entries) {
            var entry = (SpawnListEntry) value;
            var type = EntityBindings.entity(entry.entityClass.asSubclass(Entity.class));
            if (type == null || type.getCategory() == MobCategory.MISC)
                throw new IllegalArgumentException("No mob type for native spawn " + entry.entityClass);
            var count = entry.minGroupCount == entry.maxGroupCount
                    ? net.minecraft.util.valueproviders.ConstantInt.of(entry.minGroupCount)
                    : net.minecraft.util.valueproviders.UniformInt.of(entry.minGroupCount, entry.maxGroupCount);
            builder.addSpawn(type, category, ((SpawnWeightAccessor) entry).highway$weight(), count);
        }
    }

    public Set<EnvironmentAttribute<?>> attributeKeys() {
        var keys = new LinkedHashSet<EnvironmentAttribute<?>>();
        keys.add(EnvironmentAttributes.NATURAL_MOB_SPAWNS);
        keys.add(EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY);
        registry.stream().forEach(biome -> keys.addAll(biome.getAttributes().keySet()));
        return keys;
    }

    public static EnvironmentAttributeMap nativeAttributes(BiomeGenBase biome) {
        var settings = new MobSpawnSettings.Builder();
        for (var type : EnumCreatureType.values()) {
            var entries = biome.getSpawnableList(type);
            if (entries != null) addNativeEntries(settings, category(type), entries);
        }
        return EnvironmentAttributeMap.builder()
                .set(EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY, biome.getSpawningChance())
                .modify(EnvironmentAttributes.NATURAL_MOB_SPAWNS,
                MobSpawnSettingsModifier.overlay(), settings.build()).build();
    }

    public EnvironmentAttributeMap attributes(Identifier id, BiomeGenBase biome) {
        if (id != null) {
            var value = registry.get(id);
            if (value.isPresent()) return value.get().value().getAttributes();
        }
        return nativeAttributes(biome);
    }

    static List<SpawnListEntry> nativeEntries(WeightedList<SpawnerData> spawns) {
        var entries = new ArrayList<SpawnListEntry>();
        for (var spawn : spawns.unwrap()) {
            if (spawn.weight() == 0) continue;
            var count = spawn.value().count();
            entries.add(new SpawnListEntry(validateSpawn(spawn), spawn.weight(), count.minInclusive(), count.maxInclusive()));
        }
        return entries;
    }

    public static boolean hasSpawnRules() { return active() != null; }

    public static List<?> nativeSpawns(World world, EnumCreatureType type, int x, int y, int z) {
        var settings = ((ILevelExtension) world).environmentAttributes().getValue(
                EnvironmentAttributes.NATURAL_MOB_SPAWNS, new net.minecraft.core.BlockPos(x, y, z));
        return nativeEntries(settings.getMobsToSpawn(category(type)));
    }

    public static void decorate(BiomeGenBase biome, World world, int x, int z) {
        var game = HighwayResourceReload.game();
        var rules = game == null ? null : game.generation();
        if (rules == null || rules.ores.isEmpty() || world.isRemote || world.getDimensionId() != 0) return;
        for (var ore : rules.ores.getOrDefault(biome, List.of())) ore.place(world,x,z);
    }

    public EnvironmentAttributeMap attributesAt(World world, Vec3 pos) {
        int x = (int)Math.floor(pos.xCoord), y = (int)Math.floor(pos.yCoord), z = (int)Math.floor(pos.zCoord);
        if (world.provider instanceof Dimensions.Provider provider) {
            var id = provider.biomeAt(x, y, z);
            return attributes(id, provider.nativeBiome(id));
        }
        var biome = world.getBiomeGenForCoords(x, z);
        return biome == null ? EnvironmentAttributeMap.EMPTY : attributes(legacy.get(biome), biome);
    }

    private static MobSpawnCost cost(WorldServer world, EntityLiving mob) {
        var type = EntityBindings.entity(mob.getClass());
        if (type == null) return null;
        return ((ILevelExtension) world).environmentAttributes()
                .getValue(EnvironmentAttributes.NATURAL_MOB_SPAWNS, Vec3.createVectorHelper(mob.posX, mob.posY, mob.posZ))
                .getMobSpawnCost(type);
    }

    // Evaluate after the native placement checks. Mobs accepted earlier in this pack
    // are already visible in loadedEntityList, including mobs across biome borders.
    public static boolean allowsSpawn(EntityLiving candidate) {
        if (!(candidate.worldObj instanceof WorldServer world)) return true;
        var cost = cost(world, candidate);
        if (cost == null || cost.charge() == 0) return true;
        double potential = 0;
        for (Object entry : world.loadedEntityList) {
            if (!(entry instanceof EntityLiving mob) || mob == candidate || mob.isDead || mob.isNoDespawnRequired()) continue;
            var source = cost(world, mob);
            if (source == null || source.charge() == 0) continue;
            double dx = Math.floor(mob.posX) - Math.floor(candidate.posX);
            double dy = Math.floor(mob.posY) - Math.floor(candidate.posY);
            double dz = Math.floor(mob.posZ) - Math.floor(candidate.posZ);
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance == 0) return false;
            potential += source.charge() / distance;
            if (potential * cost.charge() > cost.energyBudget()) return false;
        }
        return true;
    }
}

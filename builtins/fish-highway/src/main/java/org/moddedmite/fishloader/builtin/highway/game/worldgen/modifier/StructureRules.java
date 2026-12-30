package org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier;

import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.neoforged.neoforge.common.world.ModifiableStructureInfo;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.world.StructureModifier;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;

/** A present but empty override suppresses spawning. A cleared override restores biome selection. */
public final class StructureRules {
    private static final String KEY = "fish:structure_bounds_v1";
    private static final Identifier HUT = Identifier.parse("minecraft:swamp_hut");
    private static StructureRules active() {
        var game = HighwayResourceReload.game();
        return game == null ? null : game.structures();
    }
    private final Registry<Structure> registry;
    private final RegistryAccess access;
    private final List<StructureModifier> modifiers;
    private record Hut(WeightedList<MobSpawnSettings.SpawnerData> original, Group result) {}
    private volatile Hut lastHut;
    private final Map<Identifier,Map<String,Group>> compiled;

    public static boolean matchesTag(Identifier tag, Identifier target) {
        var rules = active();
        return rules != null && rules.registry.get(target).filter(holder -> holder.is(TagKey.create(Registries.STRUCTURE, tag))).isPresent();
    }

    public StructureRules(RegistryAccess access) {
        this.access = access;
        registry = access.lookupOrThrow(Registries.STRUCTURE);
        modifiers = access.lookupOrThrow(NeoForgeRegistries.Keys.STRUCTURE_MODIFIERS).listElements()
                .map(Holder::value).toList();
        if (modifiers.isEmpty()) {
            compiled = Map.of();
            return;
        }
        var groups = new HashMap<Identifier, Map<String,Group>>();
        registry.listElements().forEach(holder -> {
            var id = holder.key().identifier();
            try {
                groups.put(id, build(holder, MobSpawnSettings.EMPTY_MOB_LIST));
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Failed to apply structure modifiers to " + id, error);
            }
        });
        compiled = Map.copyOf(groups);
    }

    private record Group(boolean whole, List<SpawnListEntry> entries) {}

    private static Structure.StructureSettings original(Structure structure, WeightedList<MobSpawnSettings.SpawnerData> monsters) {
        var settings = new Structure.StructureSettings.Builder(HolderSet.empty());
        if (structure instanceof WorldgenRegistries.Structure data) {
            var steps = GenerationStep.Decoration.values();
            if (data.step() < 0 || data.step() >= steps.length)
                throw new IllegalArgumentException("No 26.4 decoration step for R196 step " + data.step());
            settings.generationStep(steps[data.step()]);
            settings.terrainAdapation(TerrainAdjustment.fromName(data.terrainAdaptation()));
        } else if (structure == Structure.Native.SWAMP_HUT) {
            settings.spawnOverrides(Map.of(MobCategory.MONSTER, new StructureSpawnOverride(
                    StructureSpawnOverride.BoundingBoxType.PIECE, monsters)));
        }
        return settings.build();
    }

    private Map<String,Group> build(Holder<Structure> holder, WeightedList<MobSpawnSettings.SpawnerData> monsters) {
        var original = original(holder.value(), monsters);
        var info = new ModifiableStructureInfo(new ModifiableStructureInfo.StructureInfo(original));
        info.applyStructureModifiers(access, holder, modifiers);
        var settings = info.get().structureSettings();
        if (settings.step() != original.step() || settings.terrainAdaptation() != original.terrainAdaptation()
                || !settings.biomes().equals(original.biomes()))
            throw new IllegalArgumentException("R196 cannot change structure placement or terrain through spawn overrides");
        var result = new HashMap<String,Group>();
        settings.spawnOverrides().forEach((category, override) -> {
            var key = switch (category) {
                case MONSTER -> "monster";
                case AMBIENT -> "ambient";
                case CREATURE -> "animal";
                case WATER_CREATURE -> "aquatic";
                default -> throw new IllegalArgumentException("No R196 spawn category for " + category);
            };
            var entries = BiomeRules.nativeEntries(override.spawns());
            result.put(key, new Group(override.boundingBox() == StructureSpawnOverride.BoundingBoxType.STRUCTURE,
                    List.copyOf(entries)));
        });
        return Map.copyOf(result);
    }

    public static List<?> spawns(StructureIndex index, int x, int y, int z, String category, List<?> fallback) {
        var rules = active();
        if (rules == null || index == null) return fallback;
        for (var ref : index.entries()) {
            var group = rules.compiled.getOrDefault(ref.id(), Map.of()).get(category);
            if (group != null && ref.contains(x,y,z,group.whole)) return new ArrayList<>(group.entries);
        }
        return fallback;
    }

    // Vanilla R196 supplies an empty list. A modded generator may supply its own entries at query time.
    private Group hutOverride(List<?> original) {
        if (original.isEmpty()) return compiled.get(HUT).get("monster");
        var spawns = new MobSpawnSettings.Builder();
        BiomeRules.addNativeEntries(spawns, MobCategory.MONSTER, original);
        var monsters = spawns.build().getMobsToSpawn(MobCategory.MONSTER);
        var cached = lastHut;
        if (cached != null && cached.original.equals(monsters)) return cached.result;
        var result = build(registry.get(HUT).orElseThrow(), monsters).get("monster");
        lastHut = new Hut(monsters, result);
        return result;
    }

    public static List<?> hut(List<?> original, java.util.function.Supplier<List<?>> fallback) {
        var rules = active();
        if (rules == null) return original;
        if (!rules.compiled.containsKey(HUT)) return original;
        var group = rules.hutOverride(original);
        if (group != null) return new ArrayList<>(group.entries);
        return fallback.get();
    }

    public static void write(Chunk chunk, NBTTagCompound tag) {
        var index = ((StructureIndex.Holder)(Object)chunk).highway$structures();
        tag.removeTag(KEY);
        if (index == null || index.entries().isEmpty()) return;
        var list = new NBTTagList();
        for (var ref : index.entries()) {
            var data = new NBTTagCompound();
            data.setString("id",ref.id().toString());
            data.setIntArray("boxes",ref.encode());
            list.appendTag(data);
        }
        tag.setTag(KEY,list);
    }

    public static void read(Chunk chunk, NBTTagCompound tag) {
        if (!tag.hasKey(KEY)) return;
        var refs = new ArrayList<StructureIndex.Reference>();
        var list = tag.getTagList(KEY);
        for (int i = 0; i < list.tagCount(); i++) {
            var data = (NBTTagCompound)list.tagAt(i);
            refs.add(StructureIndex.Reference.decode(Identifier.parse(data.getString("id")),data.getIntArray("boxes")));
        }
        ((StructureIndex.Holder)(Object)chunk).highway$structures(new StructureIndex(refs));
    }
}

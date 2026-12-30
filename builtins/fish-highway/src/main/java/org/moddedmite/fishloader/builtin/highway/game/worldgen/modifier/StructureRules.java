package org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier;

import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierPacks;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.world.StructureModifier;
import net.neoforged.neoforge.common.world.StructureModifiers.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;

/** A present but empty override suppresses spawning. A cleared override restores biome selection. */
public final class StructureRules {
    private static final String KEY = "fish:structure_bounds_v1";
    private static final Identifier HUT = Identifier.parse("minecraft:swamp_hut");
    private static StructureRules active() {
        var game = HighwayResourceReload.game();
        return game == null ? null : game.structures();
    }
    private final ModifierPacks.Snapshot snapshot;
    private final Registry<Structure> registry;
    private final Map<Identifier,Map<String,Group>> compiled = new ConcurrentHashMap<>();

    public static boolean matchesTag(Identifier tag, Identifier target) {
        var rules = active();
        return rules != null && rules.registry.get(target).filter(holder -> holder.is(TagKey.create(Registries.STRUCTURE, tag))).isPresent();
    }

    public StructureRules(ModifierPacks.Snapshot snapshot, Registry<Structure> registry) throws IOException {
        this.snapshot = snapshot;
        this.registry = registry;
        // Validate declared targets before the first spawn tick, even in dimensions not loaded yet.
        for (var entry : snapshot.structures()) {
            var targets = switch (entry.value()) {
                case AddSpawnsStructureModifier a -> a.structures();
                case RemoveSpawnsStructureModifier r -> r.structures();
                case ClearSpawnsStructureModifier c -> c.structures();
                default -> List.<net.neoforged.neoforge.common.world.BiomeModifiers.Target>of();
            };
            for (var target : targets) {
                if (!target.tag()) groups(target.id());
                else registry.get(TagKey.create(Registries.STRUCTURE, target.id()))
                        .orElseThrow(() -> new IllegalArgumentException(entry.origin() + " missing structure tag " + target.id()))
                        .stream().map(holder -> holder.unwrapKey().orElseThrow().identifier()).forEach(this::groups);
            }
        }
    }

    private record Group(boolean whole, List<SpawnListEntry> entries) {}
    private static String category(Class<?> type) {
        if (EntityAmbientCreature.class.isAssignableFrom(type)) return "ambient";
        if (EntityWaterMob.class.isAssignableFrom(type)) return "aquatic";
        if (IMob.class.isAssignableFrom(type)) return "monster";
        if (EntityAnimal.class.isAssignableFrom(type)) return "animal";
        throw new IllegalArgumentException("No R196 spawn category for " + type);
    }

    private final class Builder implements StructureModifier.Builder {
        final Identifier id;
        final Map<String,Group> overrides = new HashMap<>();
        Builder(Identifier id) { this.id = id; }
        public boolean inTag(Identifier tag) {
            var set = registry.get(TagKey.create(Registries.STRUCTURE, tag))
                    .orElseThrow(() -> new IllegalArgumentException("Missing structure tag " + tag));
            return registry.get(id).filter(set::contains).isPresent();
        }
        public void addSpawn(Identifier entity, int weight, int min, int max) {
            addSpawn(entity, weight, min, max, false);
        }
        public void addSpawn(Identifier entity, int weight, int min, int max, boolean whole) {
            if (weight < 1 || min < 1 || max < min || max > 128) throw new IllegalArgumentException("Invalid spawn " + entity);
            var type = BiomeRules.entity(entity);
            var group = overrides.computeIfAbsent(category(type), k -> new Group(whole, new ArrayList<>()));
            if (group.whole != whole) throw new IllegalArgumentException("Conflicting bounding_box for " + id);
            group.entries.add(new SpawnListEntry(type,weight,min,max));
        }
        public void removeSpawn(Identifier entity) {
            var type = BiomeRules.entity(entity);
            for (var group : overrides.values()) group.entries.removeIf(e -> e.entityClass == type);
        }
        public void clearSpawns() { overrides.clear(); }
        public void clearSpawns(String category) {
            overrides.remove(switch (category) {
                case "creature" -> "animal";
                case "water_creature" -> "aquatic";
                default -> category;
            });
        }
    }

    private Map<String,Group> build(Identifier id, List<?> nativeMonsters) {
        var builder = new Builder(id);
        if (nativeMonsters != null) {
            var entries = new ArrayList<SpawnListEntry>();
            for (var value : nativeMonsters) entries.add((SpawnListEntry)value);
            builder.overrides.put("monster",new Group(false,entries));
        }
        for (var phase : StructureModifier.Phase.values()) for (var entry : snapshot.structures()) {
            try { entry.value().modify(id, phase, builder); }
            catch (RuntimeException e) { throw new IllegalArgumentException(entry.origin() + " structure " + id, e); }
        }
        builder.overrides.replaceAll((key, group) -> new Group(group.whole,List.copyOf(group.entries)));
        return Map.copyOf(builder.overrides);
    }

    private Map<String,Group> groups(Identifier id) {
        return compiled.computeIfAbsent(id, key -> build(key,null));
    }

    public static List<?> spawns(StructureIndex index, int x, int y, int z, String category, List<?> fallback) {
        var rules = active();
        if (rules == null || index == null) return fallback;
        for (var ref : index.entries()) {
            var group = rules.groups(ref.id()).get(category);
            if (group != null && ref.contains(x,y,z,group.whole)) return new ArrayList<>(group.entries);
        }
        return fallback;
    }

    public static List<?> hut(BiomeGenBase biome, List<?> original) {
        var rules = active();
        if (rules == null) return original;
        var group = rules.build(HUT,original).get("monster");
        if (group != null) return new ArrayList<>(group.entries);
        return BiomeRules.nativeSpawns(biome, EnumCreatureType.monster, biome.getSpawnableList(EnumCreatureType.monster));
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

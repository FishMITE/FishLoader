package org.moddedmite.fishloader.builtin.highway.game.registry.datamaps;

import java.util.Map;
import java.util.Random;
import net.minecraft.EntityLiving;
import net.minecraft.EntityList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.registries.datamaps.builtin.MonsterRoomMob;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SpawnSerialization;

public final class DungeonMobs {
    private DungeonMobs() {}

    private static String name(ResourceKey<EntityType<?>> key) {
        int slot = SpawnSerialization.entitySlot(key.identifier().toString());
        if (!EntityLiving.class.isAssignableFrom(EntityList.getClassFromID(slot)))
            throw new IllegalArgumentException("Invalid dungeon spawner entity " + key);
        return EntityList.getStringFromID(slot);
    }

    public static void validate(Map<ResourceKey<EntityType<?>>, MonsterRoomMob> mobs) {
        for (var entry : mobs.entrySet()) if (entry.getValue().weight() > 0) name(entry.getKey());
        if (!mobs.isEmpty() && mobs.values().stream().noneMatch(mob -> mob.weight() > 0))
            throw new IllegalArgumentException("Dungeon weights must include a positive entry");
    }

    public static String pick(Random random) {
        var mobs = BuiltInRegistries.ENTITY_TYPE.getDataMap(NeoForgeDataMaps.MONSTER_ROOM_MOBS);
        if (mobs.isEmpty()) return null;
        long remaining = random.nextLong(mobs.values().stream().mapToLong(MonsterRoomMob::weight).sum());
        // Map iteration order must not change generation for an existing seed.
        for (var key : mobs.keySet().stream().sorted(java.util.Comparator.comparing(ResourceKey::identifier)).toList()) {
            remaining -= mobs.get(key).weight();
            if (remaining < 0) return name(key);
        }
        throw new IllegalStateException("Invalid dungeon weights");
    }
}

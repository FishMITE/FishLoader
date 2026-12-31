package net.minecraft.world.attribute;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public interface EnvironmentAttributes {
    final class Builtins {
        static final Map<Identifier, EnvironmentAttribute<?>> ALL = new LinkedHashMap<>();
        static final Map<EnvironmentAttribute<?>, Identifier> IDS = new java.util.IdentityHashMap<>();
        static final Codec<EnvironmentAttribute<?>> HEADLESS_CODEC = Identifier.CODEC.comapFlatMap(
                id -> {
                    var value = ALL.get(id);
                    return value != null ? DataResult.success(value) : DataResult.error(() -> "Unknown environment attribute: " + id);
                },
                attr -> {
                    var id = IDS.get(attr);
                    if (id == null) throw new IllegalArgumentException("Unregistered environment attribute: " + attr);
                    return id;
                });
        private Builtins() {}
    }

    private static <Value> EnvironmentAttribute<Value> register(String id, EnvironmentAttribute.Builder<Value> builder) {
        var key = Identifier.withDefaultNamespace(id);
        var attr = builder.build();
        Builtins.ALL.put(key, attr);
        Builtins.IDS.put(attr, key);
        return attr;
    }

    // Visual attributes
    EnvironmentAttribute<Integer> FOG_COLOR = register("visual/fog_color",
            EnvironmentAttribute.builder(AttributeTypes.RGB_COLOR).defaultValue(0).syncable());
    EnvironmentAttribute<Float> FOG_START_DISTANCE = register("visual/fog_start_distance",
            EnvironmentAttribute.builder(AttributeTypes.FLOAT).defaultValue(0.0f).syncable());
    EnvironmentAttribute<Float> FOG_END_DISTANCE = register("visual/fog_end_distance",
            EnvironmentAttribute.builder(AttributeTypes.FLOAT).defaultValue(1024.0f).syncable());
    EnvironmentAttribute<Integer> WATER_FOG_COLOR = register("visual/water_fog_color",
            EnvironmentAttribute.builder(AttributeTypes.RGB_COLOR).defaultValue(0x050533).syncable());
    EnvironmentAttribute<Integer> SKY_COLOR = register("visual/sky_color",
            EnvironmentAttribute.builder(AttributeTypes.RGB_COLOR).defaultValue(0).syncable());
    EnvironmentAttribute<Float> CLOUD_HEIGHT = register("visual/cloud_height",
            EnvironmentAttribute.builder(AttributeTypes.FLOAT).defaultValue(192.33f).syncable());
    EnvironmentAttribute<Float> SUN_ANGLE = register("visual/sun_angle",
            EnvironmentAttribute.builder(AttributeTypes.ANGLE_DEGREES).defaultValue(0.0f).syncable());
    EnvironmentAttribute<Float> MOON_ANGLE = register("visual/moon_angle",
            EnvironmentAttribute.builder(AttributeTypes.ANGLE_DEGREES).defaultValue(0.0f).syncable());
    EnvironmentAttribute<Float> STAR_ANGLE = register("visual/star_angle",
            EnvironmentAttribute.builder(AttributeTypes.ANGLE_DEGREES).defaultValue(0.0f).syncable());
    EnvironmentAttribute<Float> STAR_BRIGHTNESS = register("visual/star_brightness",
            EnvironmentAttribute.builder(AttributeTypes.FLOAT).defaultValue(0.0f).syncable());

    // Gameplay attributes
    EnvironmentAttribute<Float> SKY_LIGHT_LEVEL = register("gameplay/sky_light_level",
            EnvironmentAttribute.builder(AttributeTypes.FLOAT).defaultValue(15.0f).notPositional().syncable());
    EnvironmentAttribute<MobSpawnSettings> NATURAL_MOB_SPAWNS = register("gameplay/natural_mob_spawns",
            EnvironmentAttribute.builder(AttributeTypes.MOB_SPAWN_SETTINGS).defaultValue(MobSpawnSettings.EMPTY));
    EnvironmentAttribute<Float> CREATURE_WORLD_GEN_SPAWN_PROBABILITY = register("gameplay/creature_world_gen_spawn_probability",
            EnvironmentAttribute.builder(AttributeTypes.FLOAT).defaultValue(0.1f));
    EnvironmentAttribute<Boolean> CAN_START_RAID = register("gameplay/can_start_raid",
            EnvironmentAttribute.builder(AttributeTypes.BOOLEAN).defaultValue(true));
    EnvironmentAttribute<Boolean> WATER_EVAPORATES = register("gameplay/water_evaporates",
            EnvironmentAttribute.builder(AttributeTypes.BOOLEAN).defaultValue(false).syncable());
    EnvironmentAttribute<Boolean> RESPAWN_ANCHOR_WORKS = register("gameplay/respawn_anchor_works",
            EnvironmentAttribute.builder(AttributeTypes.BOOLEAN).defaultValue(false));
    EnvironmentAttribute<Boolean> FAST_LAVA = register("gameplay/fast_lava",
            EnvironmentAttribute.builder(AttributeTypes.BOOLEAN).defaultValue(false).notPositional().syncable());
    EnvironmentAttribute<Boolean> PIGLINS_ZOMBIFY = register("gameplay/piglins_zombify",
            EnvironmentAttribute.builder(AttributeTypes.BOOLEAN).defaultValue(true).syncable());
    EnvironmentAttribute<Boolean> MONSTERS_BURN = register("gameplay/monsters_burn",
            EnvironmentAttribute.builder(AttributeTypes.BOOLEAN).defaultValue(false));
    EnvironmentAttribute<Activity> VILLAGER_ACTIVITY = register("gameplay/villager_activity",
            EnvironmentAttribute.builder(AttributeTypes.ACTIVITY).defaultValue(Activity.IDLE));
    EnvironmentAttribute<Activity> BABY_VILLAGER_ACTIVITY = register("gameplay/baby_villager_activity",
            EnvironmentAttribute.builder(AttributeTypes.ACTIVITY).defaultValue(Activity.IDLE));

    Codec<EnvironmentAttribute<?>> CODEC = new Codec<>() {
        @Override
        public <T> DataResult<Pair<EnvironmentAttribute<?>, T>> decode(DynamicOps<T> ops, T input) {
            return (RegistryBootstrap.started() ? BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.byNameCodec() : Builtins.HEADLESS_CODEC).decode(ops, input);
        }

        @Override
        public <T> DataResult<T> encode(EnvironmentAttribute<?> input, DynamicOps<T> ops, T prefix) {
            return (RegistryBootstrap.started() ? BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.byNameCodec() : Builtins.HEADLESS_CODEC).encode(input, ops, prefix);
        }
    };

    static void bootstrap() {
        Builtins.ALL.forEach((id, attr) -> {
            if (!BuiltInRegistries.ENVIRONMENT_ATTRIBUTE.containsKey(id)) {
                Registry.register(BuiltInRegistries.ENVIRONMENT_ATTRIBUTE, id, attr);
            }
        });
    }
}

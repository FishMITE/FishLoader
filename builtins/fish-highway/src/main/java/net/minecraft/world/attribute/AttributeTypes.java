package net.minecraft.world.attribute;

import com.mojang.serialization.Codec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.TriState;
import net.minecraft.world.attribute.modifier.AttributeModifier;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.joml.Vector3fc;
import org.joml.Vector4fc;

public interface AttributeTypes {
    final class Builtins {
        static final Map<Identifier, AttributeType<?>> ALL = new LinkedHashMap<>();
        private Builtins() {}
    }

    private static <T> AttributeType<T> register(String name, AttributeType<T> type) {
        Builtins.ALL.put(Identifier.withDefaultNamespace(name), type);
        return type;
    }

    AttributeType<Boolean> BOOLEAN = register("boolean", AttributeType.ofNotInterpolated(Codec.BOOL, AttributeModifier.BOOLEAN_LIBRARY));
    AttributeType<TriState> TRI_STATE = register("tri_state", AttributeType.ofNotInterpolated(TriState.CODEC));
    AttributeType<Float> FLOAT = register(
        "float",
        AttributeType.ofInterpolated(Codec.FLOAT, AttributeModifier.FLOAT_LIBRARY, LerpFunction.ofFloat(), LerpFunction.ofFloat(), value -> value, null)
    );
    AttributeType<Float> ANGLE_DEGREES = register(
        "angle_degrees",
        AttributeType.ofInterpolated(Codec.FLOAT, AttributeModifier.FLOAT_LIBRARY, LerpFunction.ofFloat(), LerpFunction.ofDegrees(90.0F), value -> value, null)
    );
    AttributeType<Vector3fc> RGB_COLOR = register(
        "rgb_color", AttributeType.ofInterpolated(ExtraCodecs.STRING_RGB_VEC3_COLOR, AttributeModifier.RGB_COLOR_LIBRARY, LerpFunction.ofColorVec3())
    );
    AttributeType<Vector4fc> ARGB_COLOR = register(
        "argb_color", AttributeType.ofInterpolated(ExtraCodecs.STRING_ARGB_VEC4_COLOR, AttributeModifier.ARGB_COLOR_LIBRARY, LerpFunction.ofColorVec4())
    );
    AttributeType<Integer> INTEGER = register(
        "integer",
        AttributeType.ofInterpolated(
            Codec.INT, AttributeModifier.INTEGER_LIBRARY, LerpFunction.ofInteger(), LerpFunction.ofInteger(), value -> value.intValue(), value -> value
        )
    );
    AttributeType<MoonPhase> MOON_PHASE = register("moon_phase", AttributeType.ofNotInterpolated(MoonPhase.CODEC));
    AttributeType<Activity> ACTIVITY = register("activity", AttributeType.ofNotInterpolated(Activity.codec()));
    AttributeType<BedRule> BED_RULE = register("bed_rule", AttributeType.ofNotInterpolated(BedRule.CODEC));
    AttributeType<ParticleOptions> PARTICLE = register("particle", AttributeType.ofNotInterpolated(ParticleTypes.CODEC));
    AttributeType<List<AmbientParticle>> AMBIENT_PARTICLES = register(
        "ambient_particles",
        AttributeType.ofInterpolated(
            AmbientParticle.CODEC.listOf(),
            AttributeModifier.listLibrary(),
            LerpFunction.ofListCrossFade((p, alpha) -> new AmbientParticle(p.particle(), p.probability() * alpha))
        )
    );
    AttributeType<BackgroundMusic> BACKGROUND_MUSIC = register("background_music", AttributeType.ofNotInterpolated(BackgroundMusic.CODEC));
    AttributeType<AmbientSounds> AMBIENT_SOUNDS = register("ambient_sounds", AttributeType.ofNotInterpolated(AmbientSounds.CODEC));
    AttributeType<MobSpawnSettings> MOB_SPAWN_SETTINGS = register(
        "mob_spawn_settings", AttributeType.ofNotInterpolated(MobSpawnSettings.CODEC, AttributeModifier.MOB_SPAWN_SETTINGS_LIBRARY)
    );
    Codec<AttributeType<?>> CODEC = Codec.lazyInitialized(() -> BuiltInRegistries.ATTRIBUTE_TYPE.byNameCodec());

    static void bootstrap() {
        Builtins.ALL.forEach((id, type) -> {
            if (!BuiltInRegistries.ATTRIBUTE_TYPE.containsKey(id)) {
                Registry.register(BuiltInRegistries.ATTRIBUTE_TYPE, id, type);
            }
        });
    }
}

package net.minecraft.world.attribute;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.modifier.AttributeModifier;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.biome.MobSpawnSettings;

public interface AttributeTypes {
    final class Builtins {
        static final Map<Identifier, AttributeType<?>> ALL = new LinkedHashMap<>();
        private Builtins() {}
    }

    private static <T> AttributeType<T> register(String name, AttributeType<T> type) {
        Builtins.ALL.put(Identifier.withDefaultNamespace(name), type);
        return type;
    }

    AttributeType<Activity> ACTIVITY = register("activity",
            AttributeType.ofNotInterpolated(Activity.codec()));

    AttributeType<Boolean> BOOLEAN = register("boolean",
            AttributeType.ofNotInterpolated(Codec.BOOL));

    AttributeType<Integer> INT = register("integer",
            AttributeType.ofNotInterpolated(Codec.INT));

    AttributeType<Float> FLOAT = register("float",
            AttributeType.ofInterpolated(Codec.FLOAT, Map.of(), LerpFunction.ofFloat()));

    AttributeType<Float> ANGLE_DEGREES = register("angle_degrees",
            AttributeType.ofInterpolated(Codec.FLOAT, Map.of(), LerpFunction.ofFloat()));

    AttributeType<Integer> RGB_COLOR = register("rgb_color",
            AttributeType.ofNotInterpolated(Codec.either(Codec.STRING, Codec.INT).comapFlatMap(
                    either -> either.map(
                            s -> {
                                if (!s.matches("#[0-9a-fA-F]{6}"))
                                    return DataResult.error(() -> "RGB color requires #RRGGBB, got " + s);
                                return DataResult.success(Integer.parseInt(s.substring(1), 16));
                            },
                            i -> i >= 0 && i <= 0xffffff
                                    ? DataResult.success(i)
                                    : DataResult.error(() -> "RGB color out of range: " + i)
                    ),
                    color -> Either.left(String.format("#%06x", color & 0xffffff)))));

    AttributeType<String> STRING = register("string",
            AttributeType.ofNotInterpolated(Codec.STRING));

    AttributeType<MobSpawnSettings> MOB_SPAWN_SETTINGS = register("mob_spawn_settings",
            AttributeType.ofNotInterpolated(MobSpawnSettings.CODEC, AttributeModifier.MOB_SPAWN_SETTINGS_LIBRARY));

    static void bootstrap() {
        Builtins.ALL.forEach((id, type) -> {
            if (!BuiltInRegistries.ATTRIBUTE_TYPE.containsKey(id)) {
                Registry.register(BuiltInRegistries.ATTRIBUTE_TYPE, id, type);
            }
        });
    }
}

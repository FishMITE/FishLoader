package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

public final class EnchantmentEffectComponents {
    private EnchantmentEffectComponents() {}

    // A separate registry keeps effect keys out of item component patches.
    public static final Codec<DataComponentMap> CODEC = Codec.lazyInitialized(() ->
            Codec.<DataComponentType<?>, Object>dispatchedMap(
                    BuiltInRegistries.ENCHANTMENT_EFFECT_COMPONENT_TYPE.byNameCodec().validate(type ->
                            type.isTransient() ? DataResult.error(() -> "Effect requires a codec") : DataResult.success(type)),
                    DataComponentType::codec).xmap(values -> {
                var builder = DataComponentMap.builder();
                values.forEach((type, value) -> put(builder, type, value));
                return builder.build();
            }, components -> {
                var values = new HashMap<DataComponentType<?>, Object>();
                for (var entry : components) values.put(entry.type(), entry.value());
                return values;
            }));

    // dispatchedMap decodes each value with the codec of its own key.
    @SuppressWarnings("unchecked")
    private static <T> void put(DataComponentMap.Builder builder, DataComponentType<T> type, Object value) {
        builder.set(type, (T) value);
    }

    public static <T> DataComponentType<List<ConditionalEffect<T>>> conditional(Codec<T> codec) {
        return DataComponentType.<List<ConditionalEffect<T>>>builder()
                .persistent(ConditionalEffect.codec(codec).listOf()).build();
    }

    public static <T> void forEach(DataComponentMap effects, DataComponentType<List<ConditionalEffect<T>>> type,
                                   EnchantmentContext context, Consumer<T> action) {
        for (var entry : effects.getOrDefault(type, List.<ConditionalEffect<T>>of()))
            if (entry.matches(context)) action.accept(entry.effect());
    }

    public static float process(DataComponentMap effects,
                                DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> type,
                                EnchantmentContext context, float value) {
        for (var entry : effects.getOrDefault(type, List.<ConditionalEffect<EnchantmentValueEffect>>of()))
            if (entry.matches(context)) value = entry.effect().process(context, value);
        return value;
    }

    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> DAMAGE =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> INCOMING_DAMAGE =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentEntityEffect>>> POST_ATTACK =
            conditional(EnchantmentEntityEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentEntityEffect>>> POST_HURT =
            conditional(EnchantmentEntityEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentEntityEffect>>> TICK =
            conditional(EnchantmentEntityEffect.CODEC);

    public static final DataComponentType<List<ConditionalEffect<EnchantmentLocationBasedEffect>>> LOCATION_CHANGED =
            conditional(EnchantmentLocationBasedEffect.CODEC);

    public static void bootstrap() {
        var effects = BuiltInRegistries.ENCHANTMENT_EFFECT_COMPONENT_TYPE;
        Registry.register(effects, "fish:damage", DAMAGE);
        Registry.register(effects, "fish:incoming_damage", INCOMING_DAMAGE);
        Registry.register(effects, "fish:post_attack", POST_ATTACK);
        Registry.register(effects, "fish:post_hurt", POST_HURT);
        Registry.register(effects, "fish:tick", TICK);
        Registry.register(effects, "fish:location_changed", LOCATION_CHANGED);
        var levels = BuiltInRegistries.ENCHANTMENT_LEVEL_BASED_VALUE_TYPE;
        Registry.register(levels, "fish:constant", LevelBasedValue.Constant.TYPE);
        Registry.register(levels, "fish:linear", LevelBasedValue.Linear.TYPE);
        Registry.register(levels, "fish:lookup", LevelBasedValue.Lookup.TYPE);
    }
}

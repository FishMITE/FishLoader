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
    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> DAMAGE_PROTECTION =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<TargetedConditionalEffect<EnchantmentEntityEffect>>> POST_ATTACK =
            DataComponentType.<List<TargetedConditionalEffect<EnchantmentEntityEffect>>>builder()
                    .persistent(TargetedConditionalEffect.codec(EnchantmentEntityEffect.CODEC).listOf()).build();
    public static final DataComponentType<List<ConditionalEffect<EnchantmentEntityEffect>>> TICK =
            conditional(EnchantmentEntityEffect.CODEC);

    public static final DataComponentType<List<ConditionalEffect<EnchantmentLocationBasedEffect>>> LOCATION_CHANGED =
            conditional(EnchantmentLocationBasedEffect.CODEC);

    public static final DataComponentType<List<EnchantmentAttributeEffect>> ATTRIBUTES =
            DataComponentType.<List<EnchantmentAttributeEffect>>builder()
                    .persistent(EnchantmentAttributeEffect.TYPE.codec().listOf()).build();

    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> ITEM_DAMAGE =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> AMMO_USE =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> BLOCK_EXPERIENCE =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> MOB_EXPERIENCE =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> PROJECTILE_COUNT =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentValueEffect>>> PROJECTILE_SPREAD =
            conditional(EnchantmentValueEffect.CODEC);
    public static final DataComponentType<List<ConditionalEffect<EnchantmentEntityEffect>>> PROJECTILE_SPAWNED =
            conditional(EnchantmentEntityEffect.CODEC);
    public static final DataComponentType<List<TargetedConditionalEffect<EnchantmentValueEffect>>> EQUIPMENT_DROPS =
            DataComponentType.<List<TargetedConditionalEffect<EnchantmentValueEffect>>>builder()
                    .persistent(TargetedConditionalEffect.equipmentDropsCodec(EnchantmentValueEffect.CODEC).listOf()).build();
    public static final DataComponentType<net.minecraft.util.Unit> PREVENT_EQUIPMENT_DROP =
            DataComponentType.<net.minecraft.util.Unit>builder().persistent(net.minecraft.util.Unit.CODEC).build();

    private static DataComponentType<LevelBasedValue> levelValue() {
        return DataComponentType.<LevelBasedValue>builder().persistent(LevelBasedValue.CODEC).build();
    }

    public static final DataComponentType<LevelBasedValue> HOST_LEVEL = levelValue();
    public static final DataComponentType<LevelBasedValue> SPEED_MULTIPLIER = levelValue();
    public static final DataComponentType<LevelBasedValue> REGENERATION_MULTIPLIER = levelValue();
    public static final DataComponentType<LevelBasedValue> ENDURANCE_MULTIPLIER = levelValue();

    public static void bootstrap() {
        var effects = BuiltInRegistries.ENCHANTMENT_EFFECT_COMPONENT_TYPE;
        Registry.register(effects, "minecraft:damage", DAMAGE);
        Registry.register(effects, "minecraft:damage_protection", DAMAGE_PROTECTION);
        Registry.register(effects, "minecraft:post_attack", POST_ATTACK);
        Registry.register(effects, "minecraft:tick", TICK);
        Registry.register(effects, "minecraft:location_changed", LOCATION_CHANGED);
        Registry.register(effects, "minecraft:attributes", ATTRIBUTES);
        Registry.register(effects, "minecraft:item_damage", ITEM_DAMAGE);
        Registry.register(effects, "minecraft:ammo_use", AMMO_USE);
        Registry.register(effects, "minecraft:block_experience", BLOCK_EXPERIENCE);
        Registry.register(effects, "minecraft:mob_experience", MOB_EXPERIENCE);
        Registry.register(effects, "minecraft:projectile_count", PROJECTILE_COUNT);
        Registry.register(effects, "minecraft:projectile_spread", PROJECTILE_SPREAD);
        Registry.register(effects, "minecraft:projectile_spawned", PROJECTILE_SPAWNED);
        Registry.register(effects, "minecraft:equipment_drops", EQUIPMENT_DROPS);
        Registry.register(effects, "minecraft:prevent_equipment_drop", PREVENT_EQUIPMENT_DROP);
        Registry.register(effects, "mite:host_level", HOST_LEVEL);
        Registry.register(effects, "mite:speed_multiplier", SPEED_MULTIPLIER);
        Registry.register(effects, "mite:regeneration_multiplier", REGENERATION_MULTIPLIER);
        Registry.register(effects, "mite:endurance_multiplier", ENDURANCE_MULTIPLIER);
        EntityEffects.bootstrap();
        var values = BuiltInRegistries.ENCHANTMENT_VALUE_EFFECT_TYPE;
        Registry.register(values, "mite:creature_damage", EnchantmentValueEffect.CreatureDamage.TYPE);
        Registry.register(values, "minecraft:add", EnchantmentValueEffect.Add.TYPE);
        Registry.register(values, "minecraft:multiply", EnchantmentValueEffect.Multiply.TYPE);
        Registry.register(values, "minecraft:set", EnchantmentValueEffect.SetValue.TYPE);
        Registry.register(values, "minecraft:exponential", EnchantmentValueEffect.Exponential.TYPE);
        Registry.register(values, "minecraft:remove_binomial", EnchantmentValueEffect.RemoveBinomial.TYPE);
        Registry.register(values, "minecraft:all_of", EnchantmentValueEffect.AllOf.TYPE);
        var levels = BuiltInRegistries.ENCHANTMENT_LEVEL_BASED_VALUE_TYPE;
        Registry.register(levels, "minecraft:linear", LevelBasedValue.Linear.TYPE);
        Registry.register(levels, "minecraft:levels_squared", LevelBasedValue.LevelsSquared.TYPE);
        Registry.register(levels, "minecraft:lookup", LevelBasedValue.Lookup.TYPE);
    }
}

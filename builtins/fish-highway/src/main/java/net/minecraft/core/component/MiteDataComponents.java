package net.minecraft.core.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.EnumQuality;
import net.minecraft.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.Unit;

public final class MiteDataComponents {
    private MiteDataComponents() {}

    public static final DataComponentType<DataComponents.Nutrients> NUTRITION =
            DataComponentType.<DataComponents.Nutrients>builder().persistent(DataComponents.Nutrients.CODEC)
                    .networkSynchronized(DataComponents.Nutrients.STREAM_CODEC).build();

    private static Identifier key(Material material) {
        return java.util.Objects.requireNonNull(BuiltInRegistries.MATERIAL.getKey(material), "Unregistered material");
    }
    public static final DataComponentType<Material> MATERIAL = DataComponentType.<Material>builder()
            .persistent(Identifier.CODEC.xmap(id -> BuiltInRegistries.MATERIAL.getValueOrThrow(id), MiteDataComponents::key))
            .networkSynchronized(Identifier.STREAM_CODEC.map(id -> BuiltInRegistries.MATERIAL.getValueOrThrow(id),
                    MiteDataComponents::key)).build();
    public static final DataComponentType<Integer> HARVEST_LEVEL = DataComponents.integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> HARVEST_REQUIREMENTS = DataComponents.integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> CRAFTING_SKILL = DataComponents.integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> REPAIR_SKILL = DataComponents.integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> REPAIR_AMOUNT = DataComponents.integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> FURNACE_FUEL = DataComponents.integer(0, Byte.MAX_VALUE);
    public static final DataComponentType<Integer> MINIMUM_HEAT = DataComponents.integer(1, Byte.MAX_VALUE);
    public static final DataComponentType<Integer> SMELTING_TICKS = DataComponents.integer(1, Short.MAX_VALUE);
    public static final DataComponentType<Float> MELEE_DAMAGE_BONUS = DataComponentType.<Float>builder()
            .persistent(Codec.floatRange(-Float.MAX_VALUE, Float.MAX_VALUE))
            .networkSynchronized(ByteBufCodecs.INT.map(Float::intBitsToFloat, Float::floatToIntBits)).build();
    public static final DataComponentType<Float> CRAFTING_DIFFICULTY = difficulty();
    public static final DataComponentType<Float> COMPONENT_DIFFICULTY = difficulty();

    private static DataComponentType<Float> difficulty() {
        return DataComponentType.<Float>builder().persistent(Codec.floatRange(0, Float.MAX_VALUE))
                .networkSynchronized(ByteBufCodecs.INT.map(Float::intBitsToFloat, Float::floatToIntBits)).build();
    }

    static void validate(DataComponentMap map) {
        if (map.has(MATERIAL)) key(map.get(MATERIAL));
        if (map.getOrDefault(HARVEST_LEVEL, 0) < 0 || map.getOrDefault(HARVEST_REQUIREMENTS, 0) < 0
                || map.getOrDefault(CRAFTING_SKILL, 0) < 0 || map.getOrDefault(REPAIR_SKILL, 0) < 0
                || map.getOrDefault(REPAIR_AMOUNT, 0) < 0)
            throw new IllegalArgumentException("Negative tool, skill or repair value");
        int heat = map.getOrDefault(FURNACE_FUEL, 0);
        int minimum = map.getOrDefault(MINIMUM_HEAT, 1);
        int ticks = map.getOrDefault(SMELTING_TICKS, 1);
        if (heat < 0 || heat > Byte.MAX_VALUE || minimum < 1 || minimum > Byte.MAX_VALUE
                || ticks < 1 || ticks > Short.MAX_VALUE) throw new IllegalArgumentException("Invalid furnace settings");
        float cost = map.getOrDefault(CRAFTING_DIFFICULTY, 0F);
        float part = map.getOrDefault(COMPONENT_DIFFICULTY, 0F);
        if (!Float.isFinite(cost) || !Float.isFinite(part) || cost < 0 || part < 0)
            throw new IllegalArgumentException("Invalid crafting difficulty");
    }

    public static final DataComponentType<Unit> ARTIFACT = DataComponents.flag();
    public static final DataComponentType<Identifier> SPAWN_EGG_ENTITY = DataComponentType.<Identifier>builder()
            .persistent(Identifier.CODEC).networkSynchronized(Identifier.STREAM_CODEC).build();
    public static final DataComponentType<Integer> SUBTYPE = DataComponents.integer(0, Short.MAX_VALUE);
    public static final DataComponentType<EnumQuality> QUALITY = DataComponentType.<EnumQuality>builder()
            .persistent(Codec.STRING.comapFlatMap(name -> {
                try { return DataResult.success(EnumQuality.valueOf(name)); }
                catch (IllegalArgumentException ex) { return DataResult.error(() -> "Unknown quality " + name); }
            }, EnumQuality::name))
            .networkSynchronized(ByteBufCodecs.stringUtf8(32).map(EnumQuality::valueOf, EnumQuality::name)).build();

    static void definitions(java.util.function.BiConsumer<String, DataComponentType<?>> define) {
        define.accept("mite:melee_damage_bonus", MELEE_DAMAGE_BONUS);
        define.accept("mite:nutrition", NUTRITION);
        define.accept("mite:material", MATERIAL);
        define.accept("mite:harvest_level", HARVEST_LEVEL);
        define.accept("mite:harvest_requirements", HARVEST_REQUIREMENTS);
        define.accept("mite:crafting_skill", CRAFTING_SKILL);
        define.accept("mite:repair_skill", REPAIR_SKILL);
        define.accept("mite:repair_amount", REPAIR_AMOUNT);
        define.accept("mite:furnace_fuel", FURNACE_FUEL);
        define.accept("mite:minimum_heat", MINIMUM_HEAT);
        define.accept("mite:smelting_ticks", SMELTING_TICKS);
        define.accept("mite:crafting_difficulty", CRAFTING_DIFFICULTY);
        define.accept("mite:component_difficulty", COMPONENT_DIFFICULTY);
        define.accept("mite:quality", QUALITY);
        define.accept("mite:artifact", ARTIFACT);
        define.accept("mite:spawn_egg_entity", SPAWN_EGG_ENTITY);
        define.accept("mite:subtype", SUBTYPE);
    }
}

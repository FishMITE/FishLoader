package net.minecraft.core.component;

import com.mojang.serialization.Codec;
import net.minecraft.EnumQuality;
import net.minecraft.Item;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class DataComponents {
    private DataComponents() {}

    public static final DataComponentType<CustomData> CUSTOM_DATA = DataComponentType.<CustomData>builder()
            .persistent(CustomData.CODEC).networkSynchronized(CustomData.STREAM_CODEC).build();
    public static final DataComponentType<String> CUSTOM_NAME = name();
    public static final DataComponentType<String> ITEM_NAME = name();

    private static DataComponentType<String> name() {
        return DataComponentType.<String>builder().persistent(Codec.STRING)
                .networkSynchronized(ByteBufCodecs.STRING_UTF8).build();
    }

    public static final DataComponentType<Integer> MAX_STACK_SIZE = integer(1, 127);
    public static final DataComponentType<Integer> MAX_DAMAGE = integer(1, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> DAMAGE = integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> REPAIR_COST = integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Unit> UNBREAKABLE = flag();
    public static final DataComponentType<Boolean> ENCHANTMENT_GLINT_OVERRIDE = DataComponentType.<Boolean>builder()
            .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build();
    public static final DataComponentType<ItemEnchantments> ENCHANTMENTS = enchantments();
    public static final DataComponentType<ItemEnchantments> STORED_ENCHANTMENTS = enchantments();
    public static final DataComponentType<ItemContainerContents> CONTAINER = DataComponentType.<ItemContainerContents>builder()
            .persistent(ItemContainerContents.CODEC).build();

    static DataComponentType<Integer> integer(int min, int max) {
        return DataComponentType.<Integer>builder().persistent(Codec.intRange(min, max))
                .networkSynchronized(ByteBufCodecs.VAR_INT).build();
    }

    static DataComponentType<Unit> flag() {
        return DataComponentType.<Unit>builder().persistent(com.mojang.serialization.MapCodec.unit(Unit.INSTANCE).codec())
                .networkSynchronized(StreamCodec.of((io, value) -> {}, io -> Unit.INSTANCE)).build();
    }

    private static DataComponentType<ItemEnchantments> enchantments() {
        return DataComponentType.<ItemEnchantments>builder().persistent(ItemEnchantments.CODEC)
                .networkSynchronized(ItemEnchantments.STREAM_CODEC).build();
    }

    public static void bootstrap() {
        var registry = BuiltInRegistries.DATA_COMPONENT_TYPE;
        Registry.register(registry, "minecraft:custom_data", CUSTOM_DATA);
        Registry.register(registry, "minecraft:custom_name", CUSTOM_NAME);
        Registry.register(registry, "minecraft:item_name", ITEM_NAME);
        Registry.register(registry, "minecraft:max_stack_size", MAX_STACK_SIZE);
        Registry.register(registry, "minecraft:max_damage", MAX_DAMAGE);
        Registry.register(registry, "minecraft:damage", DAMAGE);
        Registry.register(registry, "minecraft:repair_cost", REPAIR_COST);
        Registry.register(registry, "minecraft:unbreakable", UNBREAKABLE);
        Registry.register(registry, "minecraft:enchantment_glint_override", ENCHANTMENT_GLINT_OVERRIDE);
        Registry.register(registry, "minecraft:enchantments", ENCHANTMENTS);
        Registry.register(registry, "minecraft:stored_enchantments", STORED_ENCHANTMENTS);
        Registry.register(registry, "minecraft:container", CONTAINER);
        MiteDataComponents.bootstrap();
    }

    public static DataComponentMap defaults(Item item, DataComponentMap declared) {
        var builder = DataComponentMap.builder().set(MAX_STACK_SIZE, item.getItemStackLimit(0, 0))
                .set(REPAIR_COST, item.hasRepairCost() ? item.getRepairCost() : 0).set(ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (item.isDamageable())
            builder.set(MAX_DAMAGE, item.getMaxDamage(EnumQuality.average)).set(DAMAGE, 0);
        if (item.hasQuality()) builder.set(MiteDataComponents.QUALITY, item.getDefaultQuality());
        if (item.getHasSubtypes()) builder.set(MiteDataComponents.SUBTYPE, 0);
        return builder.addAll(declared).build();
    }

    public static void validate(Item item, DataComponentMap map) {
        int limit = map.getOrDefault(MAX_STACK_SIZE, 1);
        if (limit < 1 || limit > 127) throw new IllegalArgumentException("Invalid stack size " + limit);
        if (map.getOrDefault(REPAIR_COST, 0) < 0) throw new IllegalArgumentException("Negative repair cost");
        var quality = map.get(MiteDataComponents.QUALITY);
        if (quality != null && (!item.hasQuality() || quality.isHigherThan(item.getMaxQuality())))
            throw new IllegalArgumentException("Unsupported quality " + quality);
        int subtype = map.getOrDefault(MiteDataComponents.SUBTYPE, 0);
        if (subtype < 0 || subtype > Short.MAX_VALUE) throw new IllegalArgumentException("Invalid subtype " + subtype);
        Integer max = map.get(MAX_DAMAGE);
        if (max == null) {
            if (map.has(DAMAGE)) throw new IllegalArgumentException("Damage requires max_damage");
            return;
        }
        if (max <= 0 || (limit > 1 && (!item.isDamageable() || limit > item.getItemStackLimit(subtype, 0))))
            throw new IllegalArgumentException("Invalid max_damage or stack limit for damageable item");
        int damage = map.getOrDefault(DAMAGE, 0);
        if (damage < 0 || damage > (quality == null || quality.isAverage() ? max : Math.max(1, Math.round(max * quality.getDurabilityModifier()))))
            throw new IllegalArgumentException("Invalid damage " + damage);
    }
}

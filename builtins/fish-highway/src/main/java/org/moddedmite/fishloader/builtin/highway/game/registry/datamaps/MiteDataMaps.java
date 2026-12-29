package org.moddedmite.fishloader.builtin.highway.game.registry.datamaps;

import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.Block;
import net.minecraft.FurnaceRecipes;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.builtin.Flammable;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

public final class MiteDataMaps {
    private MiteDataMaps() {}

    private static final class Fields {
        static final Codec<Item> ITEM = Codec.lazyInitialized(() -> BuiltInRegistries.ITEM.byNameCodec());
        static final Codec<Integer> HEAT = Codec.intRange(1, 127);
    }

    public record Fuel(int burnTime, int heatLevel) {
        public static final Codec<Fuel> CODEC = Codec.mapPair(Codec.intRange(1, Integer.MAX_VALUE).fieldOf("burn_time"),
                Fields.HEAT.fieldOf("heat_level")).codec().xmap(
                p -> new Fuel(p.getFirst(), p.getSecond()), f -> Pair.of(f.burnTime, f.heatLevel));
    }

    public record Compostable(float compostingValue, Optional<List<Item>> byproducts) {
        public Compostable {
            byproducts = byproducts.map(List::copyOf);
        }

        public List<Item> byproductsFor(ItemStack source) {
            if (byproducts.isPresent()) return byproducts.get();
            var remains = source.getItem().getCompostingRemains(source);
            if (source.itemID == Block.pumpkinLantern.blockID) {
                var torch = Item.getItem(Block.torchWood);
                return remains == null ? List.of(torch) : List.of(remains, torch);
            }
            return remains == null ? List.of() : List.of(remains);
        }

        // R196 calls nextInt((int)(100 * value)). Zero disables selection.
        private static final Codec<Float> VALUE = Codec.floatRange(0, 64).validate(value ->
                value == 0 || value >= 0.01F ? DataResult.success(value)
                        : DataResult.error(() -> "Composting value must be zero or at least 0.01"));
        public static final Codec<Compostable> CODEC = RecordCodecBuilder.create(b -> b.group(
                VALUE.fieldOf("composting_value").forGetter(Compostable::compostingValue),
                Fields.ITEM.listOf(0, 64).optionalFieldOf("byproducts").forGetter(Compostable::byproducts)
        ).apply(b, Compostable::new));
    }

    public record Recycling(Item result, int count, int heatLevel) {
        public static final Codec<Recycling> CODEC = RecordCodecBuilder.<Recycling>create(b -> b.group(
                Fields.ITEM.fieldOf("result").forGetter(Recycling::result),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Recycling::count),
                Fields.HEAT.fieldOf("heat_level").forGetter(Recycling::heatLevel)
        ).apply(b, Recycling::new)).validate(value -> value.count <= new ItemStack(value.result).getMaxStackSize()
                ? DataResult.success(value) : DataResult.error(() -> "Recycling result exceeds stack limit"));
    }

    public record ToolMaterial(Optional<Float> harvestEfficiency, Optional<Integer> harvestLevel) {
        public static final Codec<ToolMaterial> CODEC = RecordCodecBuilder.<ToolMaterial>create(b -> b.group(
                Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("harvest_efficiency").forGetter(ToolMaterial::harvestEfficiency),
                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("harvest_level").forGetter(ToolMaterial::harvestLevel)
        ).apply(b, ToolMaterial::new)).validate(value -> value.harvestEfficiency.isEmpty() && value.harvestLevel.isEmpty()
                ? DataResult.error(() -> "Expected harvest_efficiency or harvest_level") : DataResult.success(value));
    }

    public record Nutrition(int nutrition, Optional<Integer> satiation) {
        private static final Codec<Integer> UNITS = Codec.intRange(0, Short.MAX_VALUE);
        public static final Codec<Nutrition> CODEC = RecordCodecBuilder.create(b -> b.group(
                UNITS.fieldOf("nutrition").forGetter(Nutrition::nutrition),
                UNITS.optionalFieldOf("satiation").forGetter(Nutrition::satiation)
        ).apply(b, Nutrition::new));
    }

    private static <R, T> DataMapType<R, T> synced(String name, ResourceKey<Registry<R>> registry, Codec<T> codec) {
        return DataMapType.builder(Identifier.parse("mite:" + name), registry, codec).synced(codec, false).build();
    }

    public static final DataMapType<Item, Fuel> FUEL = synced("fuel", Registries.ITEM, Fuel.CODEC);
    public static final DataMapType<Item, Compostable> COMPOSTABLE = synced("compostable", Registries.ITEM, Compostable.CODEC);
    public static final DataMapType<Block, Boolean> BEACON_BASE = synced("beacon_base", Registries.BLOCK, Codec.BOOL);
    public static final DataMapType<Item, Boolean> BEACON_PAYMENT = synced("beacon_payment", Registries.ITEM, Codec.BOOL);
    public static final DataMapType<Item, Recycling> RECYCLING = synced("recycling", Registries.ITEM, Recycling.CODEC);
    public static final DataMapType<Item, ToolMaterial> TOOL_MATERIAL = synced("tool_material", Registries.ITEM, ToolMaterial.CODEC);
    public static final DataMapType<Item, Nutrition> NUTRITION = synced("nutrition", Registries.ITEM, Nutrition.CODEC);
    /** Duration in game ticks. The age of an individual stack belongs in a component. */
    public static final DataMapType<Item, Integer> SHELF_LIFE = synced("shelf_life", Registries.ITEM, Codec.intRange(1, Integer.MAX_VALUE));

    public static final List<DataMapType<?, ?>> TYPES = List.of(FUEL, COMPOSTABLE, BEACON_BASE, BEACON_PAYMENT,
            RECYCLING, TOOL_MATERIAL, NUTRITION, SHELF_LIFE);

    private static <R, T> T lookup(Registry<R> registry, int slot, DataMapType<R, T> type) {
        var holder = registry.getHolder(slot).orElse(null);
        return holder == null ? null : holder.getData(type);
    }

    public static <T> T item(int slot, DataMapType<Item, T> type) {
        return RegistryBootstrap.frozen() ? lookup(BuiltInRegistries.ITEM, slot, type) : null;
    }

    // Read after virtual dispatch so even modded Item overrides obey the map.
    public static float compostingValue(Item item, float original) {
        var compost = item(item.itemID, COMPOSTABLE);
        return compost == null ? original : compost.compostingValue;
    }

    public static Fuel fuel(ItemStack stack) {
        return stack == null ? null : item(stack.itemID, FUEL);
    }

    private static final Flammable INERT = new Flammable(0, 0);

    public static Flammable fire(int slot) {
        if (!RegistryBootstrap.frozen()) return null;
        var holder = BuiltInRegistries.BLOCK.getHolder(slot).orElse(null);
        return holder == null ? null : java.util.Objects.requireNonNullElse(holder.getData(NeoForgeDataMaps.FLAMMABLE), INERT);
    }

    public static Boolean beaconBase(int slot) {
        if (!RegistryBootstrap.frozen() || slot <= 0) return null;
        var holder = BuiltInRegistries.BLOCK.getHolder(slot).orElse(null);
        if (holder == null) return null;
        var rule = holder.getData(BEACON_BASE);
        return rule == null && holder.is(BlockTags.BEACON_BASE_BLOCKS) ? Boolean.TRUE : rule;
    }

    public static boolean beaconPayment(ItemStack stack, boolean original) {
        if (stack == null) return false;
        if (!RegistryBootstrap.frozen()) return original;
        var holder = BuiltInRegistries.ITEM.getHolder(stack.itemID).orElse(null);
        if (holder == null) return original;
        var rule = holder.getData(BEACON_PAYMENT);
        return rule == null ? original || holder.is(ItemTags.BEACON_PAYMENT_ITEMS) : rule;
    }

    /** Native recipes (including data pack recipes) and sand's four-item conversion take precedence. */
    public static Recycling recycling(int slot) {
        var value = item(slot, RECYCLING);
        return value == null || slot == Block.sand.blockID || FurnaceRecipes.smelting().getSmeltingList().containsKey(slot)
                ? null : value;
    }

    public static int lifetime(ItemStack stack) {
        Integer life = RegistryBootstrap.frozen() ? lookup(BuiltInRegistries.ITEM, stack.itemID, SHELF_LIFE) : null;
        return life == null ? 6000 : life;
    }
}

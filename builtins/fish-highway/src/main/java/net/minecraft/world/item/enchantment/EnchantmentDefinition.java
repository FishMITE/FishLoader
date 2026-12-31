package net.minecraft.world.item.enchantment;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.predicates.PredicateCodecs;
import net.minecraft.Item;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import java.util.*;

public record EnchantmentDefinition(Component description, HolderSet<Item> supportedItems,
                                    Optional<HolderSet<Item>> primaryItems, Targets exclusiveSet,
                                    int weight, int maxLevel, Cost minCost, Cost maxCost, int anvilCost,
                                    List<SlotGroup> slots, DataComponentMap effects) {
    public record Cost(int base, int perLevelAboveFirst) {
        public static final Codec<Cost> CODEC = PredicateCodecs.record(i -> i.group(
                Codec.INT.fieldOf("base").forGetter(Cost::base),
                Codec.INT.fieldOf("per_level_above_first").forGetter(Cost::perLevelAboveFirst)
        ).apply(i, Cost::new));

        public int calculate(int level) {
            return Math.clamp(base + (long) perLevelAboveFirst * (level - 1), Integer.MIN_VALUE, Integer.MAX_VALUE);
        }
    }

    public enum SlotGroup {
        ANY, MAINHAND, OFFHAND, HAND, FEET, LEGS, CHEST, HEAD, ARMOR, BODY, SADDLE;

        boolean matches(EquipmentSlot slot) {
            return this == ANY || name().equals(slot.name())
                    || this == HAND && slot.getType() == EquipmentSlot.Type.HAND
                    || this == ARMOR && slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
        }
    }

    public static final Codec<EnchantmentDefinition> CODEC = PredicateCodecs.record(i -> i.group(
            Component.CODEC.fieldOf("description").forGetter(EnchantmentDefinition::description),
            RegistryCodecs.holderSet(Registries.ITEM).fieldOf("supported_items").forGetter(EnchantmentDefinition::supportedItems),
            RegistryCodecs.holderSet(Registries.ITEM).optionalFieldOf("primary_items").forGetter(EnchantmentDefinition::primaryItems),
            Targets.CODEC.optionalFieldOf("exclusive_set", Targets.EMPTY).forGetter(EnchantmentDefinition::exclusiveSet),
            Codec.intRange(1, 1024).fieldOf("weight").forGetter(EnchantmentDefinition::weight),
            Codec.intRange(1, 255).fieldOf("max_level").forGetter(EnchantmentDefinition::maxLevel),
            Cost.CODEC.fieldOf("min_cost").forGetter(EnchantmentDefinition::minCost),
            Cost.CODEC.fieldOf("max_cost").forGetter(EnchantmentDefinition::maxCost),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("anvil_cost").forGetter(EnchantmentDefinition::anvilCost),
            names(SlotGroup.values()).listOf(1, SlotGroup.values().length).fieldOf("slots").forGetter(EnchantmentDefinition::slots),
            EnchantmentEffectComponents.CODEC.optionalFieldOf("effects", DataComponentMap.EMPTY).forGetter(EnchantmentDefinition::effects)
    ).apply(i, EnchantmentDefinition::new));

    public EnchantmentDefinition {
        slots = List.copyOf(slots);
        if (slots.isEmpty() || slots.size() != Set.copyOf(slots).size() || maxLevel < 1 || maxLevel > 255
                || weight < 1 || weight > 1024 || anvilCost < 0)
            throw new IllegalArgumentException("Invalid enchantment definition " + description);
    }

    public boolean matchesSlot(EquipmentSlot slot) {
        return slots.stream().anyMatch(group -> group.matches(slot));
    }

    public int levelForCost(int power) {
        for (int level = maxLevel; level > 0; level--)
            if (minCost.calculate(level) <= power && power <= maxCost.calculate(level)) return level;
        return 0;
    }

    public int minimumCost(int level) {
        return minCost.calculate(level);
    }

    private static <E extends Enum<E>> Codec<E> names(E[] values) {
        return Codec.STRING.comapFlatMap(s -> {
            for (E value : values) if (value.name().toLowerCase(Locale.ROOT).equals(s)) return DataResult.success(value);
            return DataResult.error(() -> "Unknown value " + s);
        }, e -> e.name().toLowerCase(Locale.ROOT));
    }

    // Resolve tags against the same snapshot as the caller, after all entries have been bound.
    public record Targets(List<Identifier> ids, Optional<Identifier> tag) {
        public static final Targets EMPTY = new Targets(List.of(), Optional.empty());
        public Targets {
            ids = List.copyOf(ids);
            if (tag.isPresent() && !ids.isEmpty()) throw new IllegalArgumentException("Expected ids or a tag");
        }
        public static final Codec<Targets> CODEC = Codec.either(Codec.STRING, Identifier.CODEC.listOf())
                .comapFlatMap(e -> e.map(s -> {
                    boolean tagged = s.startsWith("#");
                    var id = Identifier.tryParse(tagged ? s.substring(1) : s);
                    if (id == null) return DataResult.error(() -> "Invalid target " + s);
                    return DataResult.success(tagged ? new Targets(List.of(), Optional.of(id))
                            : new Targets(List.of(id), Optional.empty()));
                }, ids -> DataResult.success(new Targets(ids, Optional.empty()))),
                t -> t.tag.isPresent() ? Either.left("#" + t.tag.get()) : Either.right(t.ids));

        public boolean contains(Registry<?> registry, Identifier id) {
            return matches(registry, id);
        }

        private <T> boolean matches(Registry<T> registry, Identifier id) {
            return tag.isEmpty() ? ids.contains(id) : registry.get(id)
                    .map(h -> h.is(TagKey.create(registry.key(), tag.get()))).orElse(false);
        }
    }

    public static void validate(Registry<EnchantmentDefinition> registry, Map<ResourceKey<?>, Exception> errors) {
        for (var id : registry.keySet()) {
            var key = ResourceKey.create(registry.key(), id);
            var def = registry.getValueOrThrow(id);
            if (def.effects.has(EnchantmentEffectComponents.HOST_LEVEL)
                    && !BuiltInRegistries.NATIVE_ENCHANTMENT.containsKey(id))
                errors.put(key, new IllegalArgumentException("mite:host_level requires a native slot for " + id));
            def.exclusiveSet.tag.ifPresent(tag -> {
                if (registry.get(TagKey.create(registry.key(), tag)).isEmpty())
                    errors.put(key, new IllegalArgumentException("Unknown enchantment tag #" + tag));
            });
            for (var other : def.exclusiveSet.ids)
                if (!registry.containsKey(other))
                    errors.put(key, new IllegalArgumentException("Unknown enchantment " + other));
        }
    }
}

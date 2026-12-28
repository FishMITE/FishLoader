package net.minecraft.world.item.enchantment;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.EnumRarity;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import java.util.*;

public record EnchantmentDefinition(String description, Targets supportedItems, Optional<Targets> primaryItems,
                                    Targets exclusiveSet, EnumRarity rarity, Optional<Integer> weight,
                                    int difficulty, int maxLevel, List<EquipmentSlot> slots, DataComponentMap effects) {
    private static final Codec<Integer> POSITIVE = Codec.intRange(1, Short.MAX_VALUE);
    private static final Codec<String> DESCRIPTION = Codec.either(Codec.STRING,
            Codec.STRING.fieldOf("translate").codec()).xmap(value -> value.map(key -> key, key -> key), Either::right);
    public static final Codec<EnchantmentDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
            DESCRIPTION.validate(s -> s.isBlank() ? DataResult.error(() -> "Empty translation key") : DataResult.success(s))
                    .fieldOf("description").forGetter(EnchantmentDefinition::description),
            Targets.CODEC.fieldOf("supported_items").forGetter(EnchantmentDefinition::supportedItems),
            Targets.CODEC.optionalFieldOf("primary_items").forGetter(EnchantmentDefinition::primaryItems),
            Targets.CODEC.optionalFieldOf("exclusive_set", Targets.EMPTY).forGetter(EnchantmentDefinition::exclusiveSet),
            names(EnumRarity.values()).fieldOf("rarity").forGetter(EnchantmentDefinition::rarity),
            POSITIVE.optionalFieldOf("weight").forGetter(EnchantmentDefinition::weight),
            POSITIVE.fieldOf("difficulty").forGetter(EnchantmentDefinition::difficulty),
            POSITIVE.fieldOf("max_level").forGetter(EnchantmentDefinition::maxLevel),
            names(EquipmentSlot.values()).listOf(1, EquipmentSlot.values().length).fieldOf("slots").forGetter(EnchantmentDefinition::slots),
            EnchantmentEffectComponents.CODEC.optionalFieldOf("effects", DataComponentMap.EMPTY).forGetter(EnchantmentDefinition::effects)
    ).apply(i, EnchantmentDefinition::new));

    public EnchantmentDefinition {
        slots = List.copyOf(slots);
        if (slots.isEmpty() || slots.size() != Set.copyOf(slots).size() || difficulty < 1 || maxLevel < 1
                || maxLevel > Short.MAX_VALUE || difficulty > Short.MAX_VALUE
                || weight.orElse(1) > Short.MAX_VALUE || weight.orElse(1) < 1 || description.isBlank())
            throw new IllegalArgumentException("Invalid enchantment definition " + description);
    }

    /** MITE prices single-rank enchantments as rank three. */
    public int levelForCost(int power) {
        if (power <= 0) return 0;
        int remaining = power - Math.max(0, difficulty - 10) - 1;
        if (remaining < 0) return 0;
        if (maxLevel == 1) return remaining >= 2 * difficulty ? 1 : 0;
        return Math.min(maxLevel, 1 + remaining / difficulty);
    }

    public int minimumCost(int level) {
        if (level < 1 || level > maxLevel) throw new IllegalArgumentException("Invalid level " + level);
        return 1 + Math.max(0, difficulty - 10) + (maxLevel == 1 ? 2 : level - 1) * difficulty;
    }

    public int effectiveWeight() { return weight.orElse(rarity.standard_weight); }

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
            return tag.isEmpty() ? ids.contains(id) : registry.getHolder(id)
                    .map(h -> h.is(TagKey.create(registry.key(), tag.get()))).orElse(false);
        }
    }

    public static void validate(Registry<EnchantmentDefinition> registry, Map<ResourceKey<?>, Exception> errors) {
        for (var id : registry.keySet()) {
            var key = ResourceKey.create(registry.key(), id);
            var def = registry.getValueOrThrow(id);
            if (BuiltInRegistries.ENCHANTMENT.containsKey(id))
                errors.put(key, new IllegalArgumentException("Legacy enchantment already exists: " + id));
            for (var targets : List.of(def.supportedItems, def.primaryItems.orElse(Targets.EMPTY)))
                for (var item : targets.ids)
                    if (!BuiltInRegistries.ITEM.containsKey(item))
                        errors.put(key, new IllegalArgumentException("Unknown item " + item));
            for (var targets : List.of(def.supportedItems, def.primaryItems.orElse(Targets.EMPTY)))
                targets.tag.ifPresent(tag -> {
                    if (BuiltInRegistries.ITEM.getTag(TagKey.create(BuiltInRegistries.ITEM.key(), tag)).isEmpty())
                        errors.put(key, new IllegalArgumentException("Unknown item tag #" + tag));
                });
            def.exclusiveSet.tag.ifPresent(tag -> {
                var legacy = BuiltInRegistries.ENCHANTMENT;
                if (registry.getTag(TagKey.create(registry.key(), tag)).isEmpty()
                        && legacy.getTag(TagKey.create(legacy.key(), tag)).isEmpty())
                    errors.put(key, new IllegalArgumentException("Unknown enchantment tag #" + tag));
            });
            for (var other : def.exclusiveSet.ids)
                if (!registry.containsKey(other) && !BuiltInRegistries.ENCHANTMENT.containsKey(other))
                    errors.put(key, new IllegalArgumentException("Unknown enchantment " + other));
        }
    }
}

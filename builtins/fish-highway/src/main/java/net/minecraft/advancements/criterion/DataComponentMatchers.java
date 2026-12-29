package net.minecraft.advancements.criterion;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.CustomData;

/**
 * Full 26.4 DataComponentMatchers: exact component map ("components") + partial predicates ("predicates").
 * Stores JSON elements so headless datagen never bootstraps BuiltInRegistries.DATA_COMPONENT_TYPE.
 */
public record DataComponentMatchers(Map<Identifier, JsonElement> exact, Map<Identifier, JsonElement> partial) {
    public static final DataComponentMatchers ANY = new DataComponentMatchers(Map.of(), Map.of());

    private static final Codec<JsonElement> JSON_CODEC = Codec.PASSTHROUGH.xmap(
            d -> d.convert(JsonOps.INSTANCE).getValue(),
            j -> new Dynamic<>(JsonOps.INSTANCE, j)
    );
    private static final Codec<Map<Identifier, JsonElement>> MAP_CODEC =
            Codec.unboundedMap(Identifier.CODEC, JSON_CODEC);

    public static final MapCodec<DataComponentMatchers> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            MAP_CODEC.optionalFieldOf("components", Map.of()).forGetter(DataComponentMatchers::exact),
            MAP_CODEC.optionalFieldOf("predicates", Map.of()).forGetter(DataComponentMatchers::partial)
    ).apply(i, DataComponentMatchers::new));

    public DataComponentMatchers {
        exact = copy(exact);
        partial = copy(partial);
    }

    private static Map<Identifier, JsonElement> copy(Map<Identifier, JsonElement> src) {
        if (src == null || src.isEmpty()) return Map.of();
        var map = new LinkedHashMap<Identifier, JsonElement>();
        src.forEach((k, v) -> map.put(k, v.deepCopy()));
        return Collections.unmodifiableMap(map);
    }

    public boolean isEmpty() { return exact.isEmpty() && partial.isEmpty(); }

    public boolean test(ItemStack stack, HolderLookup.Provider registries) {
        if (isEmpty()) return true;
        if (stack == null) return false;
        return Runtime.test(this, stack, registries);
    }

    public boolean test(DataComponentMap map, HolderLookup.Provider registries) {
        if (isEmpty()) return true;
        if (map == null) return false;
        return Runtime.testMap(this, map, registries);
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final Map<Identifier, JsonElement> exact = new LinkedHashMap<>();
        private final Map<Identifier, JsonElement> partial = new LinkedHashMap<>();

        public Builder exact(Identifier componentId, JsonElement value) {
            exact.put(Objects.requireNonNull(componentId), value.deepCopy());
            return this;
        }

        public <T> Builder exact(DataComponentType<T> type, T value) {
            return Runtime.encodeExact(this, type, value);
        }

        public Builder partial(Identifier predicateId, JsonElement value) {
            partial.put(Objects.requireNonNull(predicateId), value.deepCopy());
            return this;
        }

        public Builder enchantments(List<EnchantmentPredicate> predicates) {
            var arr = EnchantmentPredicate.CODEC.listOf().encodeStart(JsonOps.INSTANCE, predicates).getOrThrow();
            return partial(Identifier.withDefaultNamespace("enchantments"), arr);
        }

        public Builder storedEnchantments(List<EnchantmentPredicate> predicates) {
            var arr = EnchantmentPredicate.CODEC.listOf().encodeStart(JsonOps.INSTANCE, predicates).getOrThrow();
            return partial(Identifier.withDefaultNamespace("stored_enchantments"), arr);
        }

        public Builder damage(MinMaxBounds.Ints damage, MinMaxBounds.Ints durability) {
            var obj = new JsonObject();
            if (!damage.isAny()) obj.add("damage", MinMaxBounds.Ints.CODEC.encodeStart(JsonOps.INSTANCE, damage).getOrThrow());
            if (!durability.isAny()) obj.add("durability", MinMaxBounds.Ints.CODEC.encodeStart(JsonOps.INSTANCE, durability).getOrThrow());
            return partial(Identifier.withDefaultNamespace("damage"), obj);
        }

        public Builder customData(NbtPredicate nbt) {
            return partial(Identifier.withDefaultNamespace("custom_data"),
                    NbtPredicate.CODEC.encodeStart(JsonOps.INSTANCE, nbt).getOrThrow());
        }

        public DataComponentMatchers build() {
            return exact.isEmpty() && partial.isEmpty() ? ANY : new DataComponentMatchers(exact, partial);
        }
    }

    private static final class Runtime {
        static <T> Builder encodeExact(Builder builder, DataComponentType<T> type, T value) {
            var id = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (id == null) throw new IllegalArgumentException("Unregistered data component type: " + type);
            var json = type.codec().encodeStart(JsonOps.INSTANCE, value).getOrThrow();
            return builder.exact(id, json);
        }

        static boolean test(DataComponentMatchers matchers, ItemStack stack, HolderLookup.Provider registries) {
            var map = ((MutableDataComponentHolder) stack).getComponents();
            if (!testExact(matchers.exact, map)) return false;
            for (var entry : matchers.partial.entrySet()) {
                if (!testPartial(entry.getKey(), entry.getValue(), stack, map, registries)) return false;
            }
            return true;
        }

        static boolean testMap(DataComponentMatchers matchers, DataComponentMap map, HolderLookup.Provider registries) {
            if (!testExact(matchers.exact, map)) return false;
            for (var entry : matchers.partial.entrySet()) {
                if (!testPartial(entry.getKey(), entry.getValue(), null, map, registries)) return false;
            }
            return true;
        }

        private static boolean testExact(Map<Identifier, JsonElement> exact, DataComponentMap map) {
            for (var entry : exact.entrySet()) {
                var type = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(entry.getKey());
                if (type == null) return false;
                if (!matchesComponent(type, entry.getValue(), map)) return false;
            }
            return true;
        }

        private static <T> boolean matchesComponent(DataComponentType<T> type, JsonElement json, DataComponentMap map) {
            var parsed = type.codec().parse(JsonOps.INSTANCE, json);
            if (parsed.result().isEmpty()) return false;
            return Objects.equals(parsed.result().get(), map.get(type));
        }

        private static boolean testPartial(Identifier id, JsonElement json, ItemStack stack,
                                           DataComponentMap map, HolderLookup.Provider registries) {
            String path = id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
            return switch (path) {
                case "enchantments" -> testEnchantments(json, stack, map, false, registries);
                case "stored_enchantments" -> testEnchantments(json, stack, map, true, registries);
                case "damage" -> testDamage(json, map);
                case "custom_data" -> testCustomData(json, stack, map);
                default -> {
                    var type = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id);
                    yield type != null && matchesComponent(type, json, map);
                }
            };
        }

        private static boolean testEnchantments(JsonElement json, ItemStack stack, DataComponentMap map,
                                                boolean stored, HolderLookup.Provider registries) {
            var list = EnchantmentPredicate.CODEC.listOf().parse(JsonOps.INSTANCE, json).result();
            if (list.isEmpty()) return false;
            Map<Identifier, Integer> levels;
            if (stack != null) {
                levels = new TreeMap<>();
                var preds = list.get();
                for (var pred : preds) if (!pred.matches(stack, stored, registries)) return false;
                return true;
            } else {
                var type = stored ? net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS
                        : net.minecraft.core.component.DataComponents.ENCHANTMENTS;
                var ench = map.getOrDefault(type, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
                levels = ench.levels();
                for (var pred : list.get()) if (!pred.containedIn(levels, registries)) return false;
                return true;
            }
        }

        private static boolean testDamage(JsonElement json, DataComponentMap map) {
            if (!json.isJsonObject()) return false;
            var obj = json.getAsJsonObject();
            int damage = map.getOrDefault(net.minecraft.core.component.DataComponents.DAMAGE, 0);
            int max = map.getOrDefault(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 0);
            if (obj.has("damage")) {
                var bounds = MinMaxBounds.Ints.CODEC.parse(JsonOps.INSTANCE, obj.get("damage")).result();
                if (bounds.isEmpty() || !bounds.get().matches(damage)) return false;
            }
            if (obj.has("durability")) {
                var bounds = MinMaxBounds.Ints.CODEC.parse(JsonOps.INSTANCE, obj.get("durability")).result();
                if (bounds.isEmpty() || !bounds.get().matches(Math.max(0, max - damage))) return false;
            }
            return true;
        }

        private static boolean testCustomData(JsonElement json, ItemStack stack, DataComponentMap map) {
            var pred = NbtPredicate.CODEC.parse(JsonOps.INSTANCE, json).result();
            if (pred.isEmpty()) return false;
            CustomData custom = map.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (custom != null) {
                return pred.get().matches(custom.copyTag());
            }
            return stack != null && pred.get().matches(stack);
        }
    }
}

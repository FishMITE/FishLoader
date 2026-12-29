package net.minecraft.world.level.storage.loot.functions;

import com.google.gson.JsonElement;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Full 26.4 set_components function.
 * Stores raw JSON entries (keys with leading '!' mark explicit removal) so headless datagen never touches DataComponents.
 */
public final class SetComponentsFunction extends LootItemConditionalFunction {
    private static final Codec<JsonElement> JSON_CODEC = Codec.PASSTHROUGH.xmap(
            d -> d.convert(JsonOps.INSTANCE).getValue(),
            j -> new Dynamic<>(JsonOps.INSTANCE, j)
    );
    public static final MapCodec<SetComponentsFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(
            Codec.unboundedMap(Codec.STRING, JSON_CODEC).fieldOf("components").forGetter(f -> f.entries)
    ).apply(i, SetComponentsFunction::new));

    private final Map<String, JsonElement> entries;

    private SetComponentsFunction(List<LootItemCondition> conditions, Map<String, JsonElement> entries) {
        super(conditions);
        var copy = new LinkedHashMap<String, JsonElement>();
        entries.forEach((k, v) -> copy.put(k, v.deepCopy()));
        this.entries = Collections.unmodifiableMap(copy);
    }

    public static LootItemConditionalFunction.Builder<?> setComponent(Identifier componentId, JsonElement value) {
        return simpleBuilder(c -> new SetComponentsFunction(c, Map.of(componentId.toString(), value)));
    }

    public static LootItemConditionalFunction.Builder<?> removeComponent(Identifier componentId) {
        return simpleBuilder(c -> new SetComponentsFunction(c, Map.of("!" + componentId, new com.google.gson.JsonObject())));
    }

    public static <T> LootItemConditionalFunction.Builder<?> setComponent(DataComponentType<T> type, T value) {
        return Runtime.of(type, value);
    }

    public static LootItemConditionalFunction.Builder<?> setComponents(Map<String, JsonElement> entries) {
        return simpleBuilder(c -> new SetComponentsFunction(c, entries));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null) return null;
        return Runtime.apply(stack, entries);
    }

    @Override public LootItemFunctionType<SetComponentsFunction> getType() { return LootRegistries.SET_COMPONENTS; }

    private static final class Runtime {
        static <T> LootItemConditionalFunction.Builder<?> of(DataComponentType<T> type, T value) {
            var id = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (id == null) throw new IllegalArgumentException("Unregistered data component type: " + type);
            var json = type.codec().encodeStart(JsonOps.INSTANCE, value).getOrThrow();
            return setComponent(id, json);
        }

        static ItemStack apply(ItemStack stack, Map<String, JsonElement> entries) {
            var patch = DataComponentPatch.builder();
            for (var e : entries.entrySet()) {
                String key = e.getKey();
                boolean remove = key.startsWith("!");
                var id = Identifier.parse(remove ? key.substring(1) : key);
                var type = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id);
                if (type == null) throw new IllegalArgumentException("Unknown data component type: " + id);
                if (remove) patch.remove(type);
                else decode(patch, type, e.getValue());
            }
            ((MutableDataComponentHolder) stack).applyComponents(patch.build());
            return stack;
        }

        private static <T> void decode(DataComponentPatch.Builder patch, DataComponentType<T> type, JsonElement json) {
            patch.set(type, type.codec().parse(JsonOps.INSTANCE, json).getOrThrow());
        }
    }
}

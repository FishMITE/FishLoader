package net.minecraft.world.level.storage.loot.functions;

import net.minecraft.data.recipes.ComponentData;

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
        return setComponents(new ComponentData().set(type, value));
    }

    public static <T> LootItemConditionalFunction.Builder<?> setComponent(ComponentData.Key<T> key, T value) {
        return setComponents(new ComponentData().set(key, value));
    }

    public static LootItemConditionalFunction.Builder<?> removeComponent(DataComponentType<?> type) {
        return setComponents(new ComponentData().remove(type));
    }

    public static LootItemConditionalFunction.Builder<?> setComponents(DataComponentPatch patch) {
        return setComponents(new ComponentData().apply(patch));
    }

    public static LootItemConditionalFunction.Builder<?> setComponents(ComponentData values) {
        return setComponents(values.entries());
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
        static ItemStack apply(ItemStack stack, Map<String, JsonElement> entries) {
            var values = new LinkedHashMap<String, Dynamic<?>>();
            entries.forEach((key, value) -> values.put(key, new Dynamic<>(JsonOps.INSTANCE, value)));
            var patch = net.neoforged.neoforge.common.crafting.IngredientComponents.decode(values);
            ((MutableDataComponentHolder) stack).applyComponents(patch);
            return stack;
        }
    }
}

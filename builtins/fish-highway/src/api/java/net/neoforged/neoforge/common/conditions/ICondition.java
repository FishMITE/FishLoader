package net.neoforged.neoforge.common.conditions;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.tags.TagKey;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ICondition {
    // Composite condition codecs reference these fields during their own initialization.
    Codec<ICondition> CODEC = Codec.lazyInitialized(NeoForgeConditions::dispatchCodec);
    Codec<List<ICondition>> LIST_CODEC = CODEC.listOf();

    boolean test(IContext context);
    MapCodec<? extends ICondition> codec();

    interface IContext {
        IContext EMPTY = new IContext() {};
        IContext TAGS_INVALID = new IContext() {
            @Override public <T> boolean isTagLoaded(TagKey<T> key) { throw new UnsupportedOperationException("Tags not bound"); }
            @Override public <T> Collection<Holder<T>> getTag(TagKey<T> key) { throw new UnsupportedOperationException("Tags not bound"); }
        };

        default boolean isModLoaded(String modid) { return false; }
        default net.minecraft.core.HolderGetter.Provider registries() { return HolderLookup.Provider.EMPTY; }
        default net.minecraft.world.flag.FeatureFlagSet enabledFeatures() { return net.minecraft.world.flag.FeatureFlagSet.of(); }
        default <T> boolean isTagLoaded(TagKey<T> key) { return false; }
        default <T> Collection<Holder<T>> getTag(TagKey<T> key) { return List.of(); }
    }

    static <V, T> Optional<T> getConditionally(Codec<T> codec, DynamicOps<V> ops, V input) {
        return getWithConditionalCodec(ConditionalOps.createConditionalCodec(codec), ops, input);
    }

    static <V, T> Optional<T> getWithConditionalCodec(Codec<Optional<T>> codec, DynamicOps<V> ops, V input) {
        return codec.parse(ops, input).getOrThrow(JsonParseException::new);
    }

    static <V, T> Optional<T> getWithWithConditionsCodec(Codec<Optional<WithConditions<T>>> codec,
                                                         DynamicOps<V> ops, V input) {
        return getWithConditionalCodec(codec, ops, input).map(WithConditions::carrier);
    }

    static <V> boolean conditionsMatched(DynamicOps<V> ops, V input) {
        return getConditionally(Codec.PASSTHROUGH, ops, input).isPresent();
    }

    static void writeConditions(HolderLookup.Provider registries, JsonObject json, ICondition... conditions) {
        writeConditions(registries, json, List.of(conditions));
    }

    static void writeConditions(HolderLookup.Provider registries, JsonObject json, List<ICondition> conditions) {
        if (!conditions.isEmpty()) writeConditions(RegistryOps.forLookup(registries), json, conditions);
    }

    static void writeConditions(DynamicOps<JsonElement> ops, JsonObject json, List<ICondition> conditions) {
        if (conditions.isEmpty()) return;
        if (json.has(ConditionalOps.DEFAULT_CONDITIONS_KEY) || json.has(ConditionalOps.CONDITIONAL_VALUE_KEY))
            throw new IllegalArgumentException("Reserved condition field already present");
        json.add(ConditionalOps.DEFAULT_CONDITIONS_KEY, LIST_CODEC.encodeStart(ops, conditions).getOrThrow());
    }
}

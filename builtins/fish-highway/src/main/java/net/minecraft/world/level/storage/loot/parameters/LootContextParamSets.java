package net.minecraft.world.level.storage.loot.parameters;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;

public final class LootContextParamSets {
    private LootContextParamSets() {}

    private static final Map<Identifier, LootContextParamSet> REGISTRY = new LinkedHashMap<>();
    private static final Map<LootContextParamSet, Identifier> REVERSE = new IdentityHashMap<>();

    public static final Codec<LootContextParamSet> CODEC = Identifier.CODEC.comapFlatMap(
            id -> {
                var set = REGISTRY.get(id);
                return set != null ? DataResult.success(set) : DataResult.error(() -> "Unknown loot context param set: " + id);
            },
            set -> {
                var id = REVERSE.get(set);
                if (id == null) throw new IllegalArgumentException("Unregistered loot context param set: " + set);
                return id;
            }
    );

    public static final LootContextParamSet EMPTY = register("empty", b -> {});
    public static final LootContextParamSet CHEST = register("chest", b -> b
            .required(LootContextParams.ORIGIN).optional(LootContextParams.THIS_ENTITY));
    public static final LootContextParamSet COMMAND = register("command", b -> b
            .required(LootContextParams.ORIGIN).optional(LootContextParams.THIS_ENTITY));
    public static final LootContextParamSet SELECTOR = register("selector", b -> b
            .required(LootContextParams.ORIGIN).required(LootContextParams.THIS_ENTITY));
    public static final LootContextParamSet FISHING = register("fishing", b -> b
            .required(LootContextParams.ORIGIN).required(LootContextParams.TOOL).optional(LootContextParams.THIS_ENTITY));
    public static final LootContextParamSet ENTITY = register("entity", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ORIGIN).required(LootContextParams.DAMAGE_SOURCE)
            .optional(LootContextParams.ATTACKING_ENTITY).optional(LootContextParams.DIRECT_ATTACKING_ENTITY)
            .optional(LootContextParams.LAST_DAMAGE_PLAYER));
    public static final LootContextParamSet EQUIPMENT = register("equipment", b -> b
            .required(LootContextParams.ORIGIN).required(LootContextParams.THIS_ENTITY));
    public static final LootContextParamSet ARCHAEOLOGY = register("archaeology", b -> b
            .required(LootContextParams.ORIGIN).required(LootContextParams.THIS_ENTITY).required(LootContextParams.TOOL));
    public static final LootContextParamSet GIFT = register("gift", b -> b
            .required(LootContextParams.ORIGIN).required(LootContextParams.THIS_ENTITY));
    public static final LootContextParamSet PIGLIN_BARTER = register("barter", b -> b
            .required(LootContextParams.THIS_ENTITY));
    public static final LootContextParamSet VAULT = register("vault", b -> b
            .required(LootContextParams.ORIGIN).optional(LootContextParams.THIS_ENTITY).optional(LootContextParams.TOOL));
    public static final LootContextParamSet ADVANCEMENT_REWARD = register("advancement_reward", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ORIGIN));
    public static final LootContextParamSet ADVANCEMENT_ENTITY = register("advancement_entity", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ORIGIN));
    public static final LootContextParamSet ADVANCEMENT_LOCATION = register("advancement_location", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ORIGIN)
            .required(LootContextParams.TOOL).required(LootContextParams.BLOCK_STATE));
    public static final LootContextParamSet BLOCK_USE = register("block_use", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ORIGIN).required(LootContextParams.BLOCK_STATE));
    public static final LootContextParamSet ALL_PARAMS = register("generic", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.LAST_DAMAGE_PLAYER)
            .required(LootContextParams.DAMAGE_SOURCE).required(LootContextParams.ATTACKING_ENTITY)
            .required(LootContextParams.DIRECT_ATTACKING_ENTITY).required(LootContextParams.ORIGIN)
            .required(LootContextParams.BLOCK_STATE).required(LootContextParams.BLOCK_ENTITY)
            .required(LootContextParams.TOOL).required(LootContextParams.EXPLOSION_RADIUS)
            .optional(LootContextParams.BLOCK_BREAK_INFO));
    public static final LootContextParamSet BLOCK = register("block", b -> b
            .required(LootContextParams.BLOCK_STATE).required(LootContextParams.ORIGIN).required(LootContextParams.TOOL)
            .optional(LootContextParams.THIS_ENTITY).optional(LootContextParams.BLOCK_ENTITY)
            .optional(LootContextParams.EXPLOSION_RADIUS).optional(LootContextParams.BLOCK_BREAK_INFO));
    public static final LootContextParamSet SHEARING = register("shearing", b -> b
            .required(LootContextParams.ORIGIN).required(LootContextParams.THIS_ENTITY).required(LootContextParams.TOOL));
    public static final LootContextParamSet ENTITY_INTERACT = register("entity_interact", b -> b
            .required(LootContextParams.TARGET_ENTITY).optional(LootContextParams.INTERACTING_ENTITY)
            .required(LootContextParams.TOOL));
    public static final LootContextParamSet BLOCK_INTERACT = register("block_interact", b -> b
            .required(LootContextParams.BLOCK_STATE).optional(LootContextParams.BLOCK_ENTITY)
            .optional(LootContextParams.INTERACTING_ENTITY).optional(LootContextParams.TOOL));
    public static final LootContextParamSet ENCHANTED_DAMAGE = register("enchanted_damage", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ENCHANTMENT_LEVEL)
            .required(LootContextParams.ORIGIN).required(LootContextParams.DAMAGE_SOURCE)
            .optional(LootContextParams.DIRECT_ATTACKING_ENTITY).optional(LootContextParams.ATTACKING_ENTITY));
    public static final LootContextParamSet ENCHANTED_ITEM = register("enchanted_item", b -> b
            .required(LootContextParams.TOOL).required(LootContextParams.ENCHANTMENT_LEVEL));
    public static final LootContextParamSet ENCHANTED_LOCATION = register("enchanted_location", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ENCHANTMENT_LEVEL)
            .required(LootContextParams.ORIGIN).required(LootContextParams.ENCHANTMENT_ACTIVE));
    public static final LootContextParamSet ENCHANTED_ENTITY = register("enchanted_entity", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ENCHANTMENT_LEVEL)
            .required(LootContextParams.ORIGIN));
    public static final LootContextParamSet HIT_BLOCK = register("hit_block", b -> b
            .required(LootContextParams.THIS_ENTITY).required(LootContextParams.ENCHANTMENT_LEVEL)
            .required(LootContextParams.ORIGIN).required(LootContextParams.BLOCK_STATE));

    private static LootContextParamSet register(String name, Consumer<LootContextParamSet.Builder> config) {
        var id = Identifier.withDefaultNamespace(name);
        var builder = LootContextParamSet.builder();
        config.accept(builder);
        var set = builder.build();
        if (REGISTRY.putIfAbsent(id, set) != null) throw new IllegalArgumentException("Duplicate param set " + id);
        REVERSE.put(set, id);
        return set;
    }

    public static LootContextParamSet get(Identifier id) { return REGISTRY.get(id); }
    public static Identifier getKey(LootContextParamSet set) { return REVERSE.get(set); }
}

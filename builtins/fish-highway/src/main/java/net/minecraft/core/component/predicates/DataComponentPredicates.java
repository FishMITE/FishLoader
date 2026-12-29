package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.predicates.DataComponentPredicate.Type;
import net.minecraft.resources.Identifier;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Named definitions are available to generators before a game registry is bound. */
public final class DataComponentPredicates {
    private DataComponentPredicates() {}
    private static final Map<Identifier, Type<?>> BUILTINS = new LinkedHashMap<>();
    private static final Map<Type<?>, Identifier> NAMES = new IdentityHashMap<>();

    public static final Type<DamagePredicate> DAMAGE =
            define("damage", () -> DamagePredicate.CODEC);
    public static final Type<EnchantmentsPredicate.Enchantments> ENCHANTMENTS =
            define("enchantments", () -> EnchantmentsPredicate.Enchantments.CODEC);
    public static final Type<EnchantmentsPredicate.StoredEnchantments> STORED_ENCHANTMENTS =
            define("stored_enchantments", () -> EnchantmentsPredicate.StoredEnchantments.CODEC);
    public static final Type<PotionsPredicate> POTIONS =
            define("potion_contents", () -> PotionsPredicate.CODEC);
    public static final Type<CustomDataPredicate> CUSTOM_DATA =
            define("custom_data", () -> CustomDataPredicate.CODEC);
    public static final Type<ContainerPredicate> CONTAINER =
            define("container", () -> ContainerPredicate.CODEC);
    public static final Type<FireworkExplosionPredicate> FIREWORK_EXPLOSION =
            define("firework_explosion", () -> FireworkExplosionPredicate.CODEC);
    public static final Type<FireworksPredicate> FIREWORKS =
            define("fireworks", () -> FireworksPredicate.CODEC);
    public static final Type<WritableBookPredicate> WRITABLE_BOOK =
            define("writable_book_content", () -> WritableBookPredicate.CODEC);
    public static final Type<WrittenBookPredicate> WRITTEN_BOOK =
            define("written_book_content", () -> WrittenBookPredicate.CODEC);
    public static final Type<AttributeModifiersPredicate> ATTRIBUTE_MODIFIERS =
            define("attribute_modifiers", () -> AttributeModifiersPredicate.CODEC);
    public static final Type<CustomModelDataPredicate> CUSTOM_MODEL_DATA =
            define("custom_model_data", () -> CustomModelDataPredicate.CODEC);
    public static final Type<FoodPredicate> FOOD =
            define("food", () -> FoodPredicate.CODEC);
    public static final Type<ConsumablePredicate> CONSUMABLE =
            define("consumable", () -> ConsumablePredicate.CODEC);
    public static final Type<NutrientsPredicate> NUTRITION =
            define("mite:nutrition", () -> NutrientsPredicate.CODEC);
    public static final Type<ToolPredicate> TOOL =
            define("tool", () -> ToolPredicate.CODEC);
    public static final Type<WeaponPredicate> WEAPON =
            define("weapon", () -> WeaponPredicate.CODEC);
    public static final Type<TooltipDisplayPredicate> TOOLTIP_DISPLAY =
            define("tooltip_display", () -> TooltipDisplayPredicate.CODEC);
    public static final Type<UseRemainderPredicate> USE_REMAINDER =
            define("use_remainder", () -> UseRemainderPredicate.CODEC);
    public static final Type<UseCooldownPredicate> USE_COOLDOWN =
            define("use_cooldown", () -> UseCooldownPredicate.CODEC);
    public static final Type<EquippablePredicate> EQUIPPABLE =
            define("equippable", () -> EquippablePredicate.CODEC);
    public static final Type<DeathProtectionPredicate> DEATH_PROTECTION =
            define("death_protection", () -> DeathProtectionPredicate.CODEC);
    public static final Type<BlocksAttacksPredicate> BLOCKS_ATTACKS =
            define("blocks_attacks", () -> BlocksAttacksPredicate.CODEC);
    public static final Type<DamageResistantPredicate> DAMAGE_RESISTANT =
            define("damage_resistant", () -> DamageResistantPredicate.CODEC);
    public static final Type<AdventurePredicate> CAN_BREAK =
            define("can_break", () -> AdventurePredicate.codec(DataComponents.CAN_BREAK));
    public static final Type<AdventurePredicate> CAN_PLACE_ON =
            define("can_place_on", () -> AdventurePredicate.codec(DataComponents.CAN_PLACE_ON));
    public static final Type<MapIdPredicate> MAP_ID =
            define("map_id", () -> MapIdPredicate.CODEC);
    public static final Type<MapDecorationsPredicate> MAP_DECORATIONS =
            define("map_decorations", () -> MapDecorationsPredicate.CODEC);
    public static final Type<TagPredicate> BLOCK_STATE =
            define("block_state", () -> TagPredicate.codec(DataComponents.BLOCK_STATE));
    public static final Type<TagPredicate> ENTITY_DATA =
            define("entity_data", () -> TagPredicate.codec(DataComponents.ENTITY_DATA));
    public static final Type<TagPredicate> BLOCK_ENTITY_DATA =
            define("block_entity_data", () -> TagPredicate.codec(DataComponents.BLOCK_ENTITY_DATA));

    private static <P extends DataComponentPredicate> Type<P> define(String name, Supplier<Codec<P>> codec) {
        var id = Identifier.parse(name);
        var type = new DataComponentPredicate.ConcreteType<>(Codec.lazyInitialized(codec));
        if (BUILTINS.putIfAbsent(id, type) != null) throw new IllegalStateException("Duplicate predicate " + id);
        NAMES.put(type, id);
        return type;
    }

    public static void bootstrap() {
        BUILTINS.forEach((id, type) -> Registry.register(DATA_COMPONENT_PREDICATE_TYPE, id, type));
    }

    // Explicit presence keys remain distinct from same-name predicates with non-object codecs.
    static DataResult<Type<?>> decodeKey(String key) {
        boolean presence = key.startsWith("?");
        var id = Identifier.tryParse(presence ? key.substring(1) : key);
        if (id == null) return DataResult.error(() -> "Invalid predicate key " + key);
        if (!presence) return resolve(id);
        var component = DATA_COMPONENT_TYPE.getValue(id);
        return component != null ? DataResult.success(new AnyValue.Type(component))
                : DataResult.error(() -> "Unknown component " + id);
    }

    static DataResult<String> encodeKey(Type<?> type) {
        return name(type).map(id -> type instanceof AnyValue.Type && DATA_COMPONENT_PREDICATE_TYPE.getValue(id) != null
                ? "?" + id : id.toString());
    }

    static DataResult<Type<?>> resolve(Identifier id) {
        var builtin = BUILTINS.get(id);
        if (builtin != null) return DataResult.success(builtin);
        var custom = DATA_COMPONENT_PREDICATE_TYPE.getValue(id);
        if (custom != null) return DataResult.success(custom);
        var component = DATA_COMPONENT_TYPE.getValue(id);
        if (component != null) return DataResult.success(new AnyValue.Type(component));
        return DataResult.error(() -> "Unknown component predicate " + id);
    }

    static DataResult<Identifier> name(Type<?> type) {
        if (type instanceof DataComponentPredicate.NamedType<?> named) return DataResult.success(named.id());
        var id = NAMES.get(type);
        if (id == null) id = type instanceof AnyValue.Type any ? DATA_COMPONENT_TYPE.getKey(any.component())
                : DATA_COMPONENT_PREDICATE_TYPE.getKey(type);
        return id != null ? DataResult.success(id) : DataResult.error(() -> "Unregistered component predicate " + type);
    }
}

package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.component.*;
import net.minecraft.advancements.criterion.MinMaxBounds.*;
import net.minecraft.core.component.predicates.DataComponentPredicate.Type;
import net.minecraft.resources.Identifier;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Named definitions are available to generators before a game registry is bound. */
public final class DataComponentPredicates {
    private DataComponentPredicates() {}
    private static final Map<Identifier, Type<?>> BUILTINS = new LinkedHashMap<>();
    private static final Map<Type<?>, Identifier> NAMES = new IdentityHashMap<>();

    public static final Type<DamagePredicate> DAMAGE =
            define("damage", DamagePredicate.class, () -> DamagePredicate.CODEC);
    public static final Type<EnchantmentsPredicate.Enchantments> ENCHANTMENTS =
            define("enchantments", EnchantmentsPredicate.Enchantments.class, () -> EnchantmentsPredicate.Enchantments.CODEC);
    public static final Type<EnchantmentsPredicate.StoredEnchantments> STORED_ENCHANTMENTS =
            define("stored_enchantments", EnchantmentsPredicate.StoredEnchantments.class, () -> EnchantmentsPredicate.StoredEnchantments.CODEC);
    public static final Type<PotionsPredicate> POTIONS =
            define("potion_contents", PotionsPredicate.class, () -> PotionsPredicate.CODEC);
    public static final Type<CustomDataPredicate> CUSTOM_DATA =
            define("custom_data", CustomDataPredicate.class, () -> CustomDataPredicate.CODEC);
    public static final Type<ContainerPredicate> CONTAINER =
            define("container", ContainerPredicate.class, () -> ContainerPredicate.CODEC);
    public static final Type<FireworkExplosionPredicate> FIREWORK_EXPLOSION =
            define("firework_explosion", FireworkExplosionPredicate.class, () -> FireworkExplosionPredicate.CODEC);
    public static final Type<FireworksPredicate> FIREWORKS =
            define("fireworks", FireworksPredicate.class, () -> FireworksPredicate.CODEC);
    public static final Type<WritableBookPredicate> WRITABLE_BOOK =
            define("writable_book_content", WritableBookPredicate.class, () -> WritableBookPredicate.CODEC);
    public static final Type<WrittenBookPredicate> WRITTEN_BOOK =
            define("written_book_content", WrittenBookPredicate.class, () -> WrittenBookPredicate.CODEC);
    public static final Type<AttributeModifiersPredicate> ATTRIBUTE_MODIFIERS =
            define("attribute_modifiers", AttributeModifiersPredicate.class, () -> AttributeModifiersPredicate.CODEC);
    public static final Type<CustomModelDataPredicate> CUSTOM_MODEL_DATA =
            define("custom_model_data", CustomModelDataPredicate.class, () -> CustomModelDataPredicate.CODEC);
    public static final Type<FoodPredicate> FOOD =
            define("food", FoodPredicate.class, () -> FoodPredicate.CODEC);
    public static final Type<ConsumablePredicate> CONSUMABLE =
            define("consumable", ConsumablePredicate.class, () -> ConsumablePredicate.CODEC);
    public static final Type<NutrientsPredicate> NUTRITION =
            define("mite:nutrition", NutrientsPredicate.class, () -> NutrientsPredicate.CODEC);
    public static final Type<ToolPredicate> TOOL =
            define("tool", ToolPredicate.class, () -> ToolPredicate.CODEC);
    public static final Type<WeaponPredicate> WEAPON =
            define("weapon", WeaponPredicate.class, () -> WeaponPredicate.CODEC);
    public static final Type<TooltipDisplayPredicate> TOOLTIP_DISPLAY =
            define("tooltip_display", TooltipDisplayPredicate.class, () -> TooltipDisplayPredicate.CODEC);
    public static final Type<UseRemainderPredicate> USE_REMAINDER =
            define("use_remainder", UseRemainderPredicate.class, () -> UseRemainderPredicate.CODEC);
    public static final Type<UseCooldownPredicate> USE_COOLDOWN =
            define("use_cooldown", UseCooldownPredicate.class, () -> UseCooldownPredicate.CODEC);
    public static final Type<EquippablePredicate> EQUIPPABLE =
            define("equippable", EquippablePredicate.class, () -> EquippablePredicate.CODEC);
    public static final Type<DeathProtectionPredicate> DEATH_PROTECTION =
            define("death_protection", DeathProtectionPredicate.class, () -> DeathProtectionPredicate.CODEC);
    public static final Type<BlocksAttacksPredicate> BLOCKS_ATTACKS =
            define("blocks_attacks", BlocksAttacksPredicate.class, () -> BlocksAttacksPredicate.CODEC);
    public static final Type<DamageResistantPredicate> DAMAGE_RESISTANT =
            define("damage_resistant", DamageResistantPredicate.class, () -> DamageResistantPredicate.CODEC);
    public static final Type<AdventurePredicate> CAN_BREAK =
            bind("can_break", new DataComponentPredicate.ConcreteType<>(AdventurePredicate.class,
                    Codec.lazyInitialized(() -> AdventurePredicate.codec(DataComponents.CAN_BREAK)),
                    value -> value.componentType() == DataComponents.CAN_BREAK));
    public static final Type<AdventurePredicate> CAN_PLACE_ON =
            bind("can_place_on", new DataComponentPredicate.ConcreteType<>(AdventurePredicate.class,
                    Codec.lazyInitialized(() -> AdventurePredicate.codec(DataComponents.CAN_PLACE_ON)),
                    value -> value.componentType() == DataComponents.CAN_PLACE_ON));
    public static final Type<MapIdPredicate> MAP_ID =
            define("map_id", MapIdPredicate.class, () -> MapIdPredicate.CODEC);
    public static final Type<MapDecorationsPredicate> MAP_DECORATIONS =
            define("map_decorations", MapDecorationsPredicate.class, () -> MapDecorationsPredicate.CODEC);
    public static final Type<TagPredicate> BLOCK_STATE =
            bind("block_state", new DataComponentPredicate.ConcreteType<>(TagPredicate.class,
                    Codec.lazyInitialized(() -> TagPredicate.codec(DataComponents.BLOCK_STATE)),
                    value -> value.componentType() == DataComponents.BLOCK_STATE));
    public static final Type<TagPredicate> ENTITY_DATA =
            bind("entity_data", new DataComponentPredicate.ConcreteType<>(TagPredicate.class,
                    Codec.lazyInitialized(() -> TagPredicate.codec(DataComponents.ENTITY_DATA)),
                    value -> value.componentType() == DataComponents.ENTITY_DATA));
    public static final Type<TagPredicate> BLOCK_ENTITY_DATA =
            bind("block_entity_data", new DataComponentPredicate.ConcreteType<>(TagPredicate.class,
                    Codec.lazyInitialized(() -> TagPredicate.codec(DataComponents.BLOCK_ENTITY_DATA)),
                    value -> value.componentType() == DataComponents.BLOCK_ENTITY_DATA));

    public static final ComponentValuePredicate.Type<Ints> MAX_STACK_SIZE =
            bind("max_stack_size", new ComponentValuePredicate.Type<>(() -> DataComponents.MAX_STACK_SIZE,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> MAX_DAMAGE =
            bind("max_damage", new ComponentValuePredicate.Type<>(() -> DataComponents.MAX_DAMAGE,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> REPAIR_COST =
            bind("repair_cost", new ComponentValuePredicate.Type<>(() -> DataComponents.REPAIR_COST,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> COOKING_FUEL =
            bind("cooking_fuel", new ComponentValuePredicate.Type<>(() -> DataComponents.COOKING_FUEL,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> ENCHANTABLE =
            bind("enchantable", new ComponentValuePredicate.Type<>(() -> DataComponents.ENCHANTABLE,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> DYED_COLOR =
            bind("dyed_color", new ComponentValuePredicate.Type<>(() -> DataComponents.DYED_COLOR,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> SUBTYPE =
            bind("mite:subtype", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.SUBTYPE,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> HARVEST_LEVEL =
            bind("mite:harvest_level", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.HARVEST_LEVEL,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> HARVEST_REQUIREMENTS =
            bind("mite:harvest_requirements", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.HARVEST_REQUIREMENTS,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> CRAFTING_SKILL =
            bind("mite:crafting_skill", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.CRAFTING_SKILL,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> REPAIR_SKILL =
            bind("mite:repair_skill", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.REPAIR_SKILL,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> REPAIR_AMOUNT =
            bind("mite:repair_amount", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.REPAIR_AMOUNT,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> FURNACE_FUEL =
            bind("mite:furnace_fuel", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.FURNACE_FUEL,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> MINIMUM_HEAT =
            bind("mite:minimum_heat", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.MINIMUM_HEAT,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Ints> SMELTING_TICKS =
            bind("mite:smelting_ticks", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.SMELTING_TICKS,
                    "value", Ints.CODEC, Ints::matches));
    public static final ComponentValuePredicate.Type<Doubles> CRAFTING_DIFFICULTY =
            bind("mite:crafting_difficulty", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.CRAFTING_DIFFICULTY,
                    "value", Doubles.CODEC, (range, value) -> range.matches(value)));
    public static final ComponentValuePredicate.Type<Doubles> COMPONENT_DIFFICULTY =
            bind("mite:component_difficulty", new ComponentValuePredicate.Type<>(() -> MiteDataComponents.COMPONENT_DIFFICULTY,
                    "value", Doubles.CODEC, (range, value) -> range.matches(value)));
    public static final ComponentValuePredicate.Type<CollectionPredicate<String>> LORE =
            bind("lore", new ComponentValuePredicate.Type<>(() -> DataComponents.LORE,
                    "lines", CollectionPredicate.codec(Codec.STRING), (p, v) -> p.test(v.lines(), String::equals)));
    public static final ComponentValuePredicate.Type<CollectionPredicate<Identifier>> REPAIRABLE =
            bind("repairable", new ComponentValuePredicate.Type<>(() -> DataComponents.REPAIRABLE,
                    "items", CollectionPredicate.codec(Identifier.CODEC), (p, v) -> p.test(v.items().stream().map(h -> h.unwrapKey().orElseThrow().identifier()).toList(), Identifier::equals)));
    public static final ComponentValuePredicate.Type<Identifier> CONTAINER_LOOT =
            bind("container_loot", new ComponentValuePredicate.Type<>(() -> DataComponents.CONTAINER_LOOT,
                    "loot_table", Identifier.CODEC, (p, v) -> p.equals(v.lootTable())));

    private static <P extends DataComponentPredicate> Type<P> define(String name, Class<P> valueClass, Supplier<Codec<P>> codec) {
        return bind(name, new DataComponentPredicate.ConcreteType<>(valueClass, Codec.lazyInitialized(codec)));
    }

    private static <T extends Type<?>> T bind(String name, T type) {
        var id = Identifier.parse(name);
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
        return name(type).map(id -> type instanceof AnyValue.Type ? "?" + id : id.toString());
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
        if (type instanceof AnyValue.Type any) {
            id = any.component().declaredId();
            if (id == null) id = DataComponents.nameOf(any.component());
        } else if (id == null) id = DATA_COMPONENT_PREDICATE_TYPE.getKey(type);
        return id != null ? DataResult.success(id) : DataResult.error(() -> "Unregistered component predicate " + type);
    }
}

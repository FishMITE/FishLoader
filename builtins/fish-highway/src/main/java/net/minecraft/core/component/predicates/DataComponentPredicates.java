package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.component.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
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
    public static final Type<NutrientsPredicate> NUTRITION =
            define("mite:nutrition", NutrientsPredicate.class, () -> NutrientsPredicate.CODEC);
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

    static DataResult<Type<?>> resolve(Identifier id) {
        var builtin = BUILTINS.get(id);
        if (builtin != null) return DataResult.success(builtin);
        if (id.getNamespace().equals("minecraft")) return DataResult.error(() -> "Unknown component predicate " + id);
        var custom = DATA_COMPONENT_PREDICATE_TYPE.getValue(id);
        if (custom != null) return DataResult.success(custom);
        return DataResult.error(() -> "Unknown component predicate " + id);
    }

    static DataResult<Identifier> name(Type<?> type) {
        if (type instanceof DataComponentPredicate.NamedType<?> named) return DataResult.success(named.id());
        var id = NAMES.get(type);
        if (id == null) id = DATA_COMPONENT_PREDICATE_TYPE.getKey(type);
        return id != null ? DataResult.success(id) : DataResult.error(() -> "Unregistered component predicate " + type);
    }
}

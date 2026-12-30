package net.minecraft.world.level.storage.loot;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.entries.*;
import net.minecraft.world.level.storage.loot.functions.*;
import net.minecraft.world.level.storage.loot.predicates.*;
import net.minecraft.world.level.storage.loot.providers.number.*;
import net.neoforged.neoforge.common.loot.CanItemPerformAbility;
import net.neoforged.neoforge.common.loot.LootTableIdCondition;

/**
 * Game-independent loot type registries so headless datagen (DataMain) never triggers BuiltInRegistries.<clinit>().
 * BuiltInRegistries aliases these exact Registry instances.
 */
public final class LootRegistries {
    private LootRegistries() {}

    public static final Registry<LootPoolEntryType> POOL_ENTRY_TYPE = new MappedRegistry<>(Registries.LOOT_POOL_ENTRY_TYPE);
    public static final Registry<LootItemConditionType> CONDITION_TYPE = new MappedRegistry<>(Registries.LOOT_CONDITION_TYPE);
    public static final Registry<LootItemFunctionType<?>> FUNCTION_TYPE = new MappedRegistry<>(Registries.LOOT_FUNCTION_TYPE);
    public static final Registry<LootNumberProviderType> NUMBER_PROVIDER_TYPE = new MappedRegistry<>(Registries.LOOT_NUMBER_PROVIDER_TYPE);

    // Number providers
    public static final LootNumberProviderType CONSTANT = registerNumber("constant", new LootNumberProviderType(ConstantValue.CODEC));
    public static final LootNumberProviderType UNIFORM = registerNumber("uniform", new LootNumberProviderType(UniformGenerator.CODEC));
    public static final LootNumberProviderType BINOMIAL = registerNumber("binomial", new LootNumberProviderType(BinomialDistributionGenerator.CODEC));
    public static final LootNumberProviderType SCORE = registerNumber("score", new LootNumberProviderType(ScoreboardValue.CODEC));
    public static final LootNumberProviderType STORAGE = registerNumber("storage", new LootNumberProviderType(StorageValue.CODEC));
    public static final LootNumberProviderType ENCHANTMENT_LEVEL = registerNumber("enchantment_level", new LootNumberProviderType(EnchantmentLevelProvider.CODEC));

    // Conditions
    public static final LootItemConditionType INVERTED = registerCondition("inverted", new LootItemConditionType(InvertedLootItemCondition.CODEC));
    public static final LootItemConditionType ANY_OF = registerCondition("any_of", new LootItemConditionType(AnyOfCondition.CODEC));
    public static final LootItemConditionType ALL_OF = registerCondition("all_of", new LootItemConditionType(AllOfCondition.CODEC));
    public static final LootItemConditionType RANDOM_CHANCE = registerCondition("random_chance", new LootItemConditionType(LootItemRandomChanceCondition.CODEC));
    public static final LootItemConditionType RANDOM_CHANCE_WITH_ENCHANTED_BONUS = registerCondition("random_chance_with_enchanted_bonus", new LootItemConditionType(LootItemRandomChanceWithEnchantedBonusCondition.CODEC));
    public static final LootItemConditionType ENTITY_PROPERTIES = registerCondition("entity_properties", new LootItemConditionType(LootItemEntityPropertyCondition.CODEC));
    public static final LootItemConditionType KILLED_BY_PLAYER = registerCondition("killed_by_player", new LootItemConditionType(LootItemKilledByPlayerCondition.CODEC));
    public static final LootItemConditionType ENTITY_SCORES = registerCondition("entity_scores", new LootItemConditionType(EntityHasScoreCondition.CODEC));
    public static final LootItemConditionType BLOCK_STATE_PROPERTY = registerCondition("block_state_property", new LootItemConditionType(LootItemBlockStatePropertyCondition.CODEC));
    public static final LootItemConditionType MATCH_TOOL = registerCondition("match_tool", new LootItemConditionType(MatchTool.CODEC));
    public static final LootItemConditionType TABLE_BONUS = registerCondition("table_bonus", new LootItemConditionType(BonusLevelTableCondition.CODEC));
    public static final LootItemConditionType SURVIVES_EXPLOSION = registerCondition("survives_explosion", new LootItemConditionType(ExplosionCondition.CODEC));
    public static final LootItemConditionType DAMAGE_SOURCE_PROPERTIES = registerCondition("damage_source_properties", new LootItemConditionType(DamageSourceCondition.CODEC));
    public static final LootItemConditionType LOCATION_CHECK = registerCondition("location_check", new LootItemConditionType(LocationCheck.CODEC));
    public static final LootItemConditionType WEATHER_CHECK = registerCondition("weather_check", new LootItemConditionType(WeatherCheck.CODEC));
    public static final LootItemConditionType REFERENCE_CONDITION = registerCondition("reference", new LootItemConditionType(ConditionReference.CODEC));
    public static final LootItemConditionType TIME_CHECK = registerCondition("time_check", new LootItemConditionType(TimeCheck.CODEC));
    public static final LootItemConditionType VALUE_CHECK = registerCondition("value_check", new LootItemConditionType(ValueCheckCondition.CODEC));
    public static final LootItemConditionType ENCHANTMENT_ACTIVE_CHECK = registerCondition("enchantment_active_check", new LootItemConditionType(EnchantmentActiveCheck.CODEC));
    public static final LootItemConditionType FISH_BLOCK_METADATA = registerCondition("fish:block_metadata", new LootItemConditionType(BlockMetadataCondition.CODEC));
    public static final LootItemConditionType NEOFORGE_LOOT_TABLE_ID = registerCondition("neoforge:loot_table_id", new LootItemConditionType(LootTableIdCondition.CODEC));
    public static final LootItemConditionType NEOFORGE_CAN_ITEM_PERFORM_ABILITY = registerCondition("neoforge:can_item_perform_ability", new LootItemConditionType(CanItemPerformAbility.CODEC));

    // Functions
    public static final LootItemFunctionType<SetItemCountFunction> SET_COUNT = registerFunction("set_count", new LootItemFunctionType<>(SetItemCountFunction.CODEC));
    public static final LootItemFunctionType<LimitCount> LIMIT_COUNT = registerFunction("limit_count", new LootItemFunctionType<>(LimitCount.CODEC));
    public static final LootItemFunctionType<ApplyBonusCount> APPLY_BONUS = registerFunction("apply_bonus", new LootItemFunctionType<>(ApplyBonusCount.CODEC));
    public static final LootItemFunctionType<EnchantedCountIncreaseFunction> ENCHANTED_COUNT_INCREASE = registerFunction("enchanted_count_increase", new LootItemFunctionType<>(EnchantedCountIncreaseFunction.CODEC));
    public static final LootItemFunctionType<ApplyExplosionDecay> EXPLOSION_DECAY = registerFunction("explosion_decay", new LootItemFunctionType<>(ApplyExplosionDecay.CODEC));
    public static final LootItemFunctionType<SmeltItemFunction> FURNACE_SMELT = registerFunction("furnace_smelt", new LootItemFunctionType<>(SmeltItemFunction.CODEC));
    public static final LootItemFunctionType<SetComponentsFunction> SET_COMPONENTS = registerFunction("set_components", new LootItemFunctionType<>(SetComponentsFunction.CODEC));
    public static final LootItemFunctionType<CopyComponentsFunction> COPY_COMPONENTS = registerFunction("copy_components", new LootItemFunctionType<>(CopyComponentsFunction.CODEC));
    public static final LootItemFunctionType<CopyBlockState> COPY_STATE = registerFunction("copy_state", new LootItemFunctionType<>(CopyBlockState.CODEC));
    public static final LootItemFunctionType<SetItemDamageFunction> SET_DAMAGE = registerFunction("set_damage", new LootItemFunctionType<>(SetItemDamageFunction.CODEC));
    public static final LootItemFunctionType<SetNameFunction> SET_NAME = registerFunction("set_name", new LootItemFunctionType<>(SetNameFunction.CODEC));
    public static final LootItemFunctionType<SetLoreFunction> SET_LORE = registerFunction("set_lore", new LootItemFunctionType<>(SetLoreFunction.CODEC));
    public static final LootItemFunctionType<SetEnchantmentsFunction> SET_ENCHANTMENTS = registerFunction("set_enchantments", new LootItemFunctionType<>(SetEnchantmentsFunction.CODEC));
    public static final LootItemFunctionType<EnchantRandomlyFunction> ENCHANT_RANDOMLY = registerFunction("enchant_randomly", new LootItemFunctionType<>(EnchantRandomlyFunction.CODEC));
    public static final LootItemFunctionType<EnchantWithLevelsFunction> ENCHANT_WITH_LEVELS = registerFunction("enchant_with_levels", new LootItemFunctionType<>(EnchantWithLevelsFunction.CODEC));
    public static final LootItemFunctionType<SetCustomDataFunction> SET_CUSTOM_DATA = registerFunction("set_custom_data", new LootItemFunctionType<>(SetCustomDataFunction.CODEC));
    public static final LootItemFunctionType<SequenceFunction> SEQUENCE_FUNCTION = registerFunction("sequence", new LootItemFunctionType<>(SequenceFunction.CODEC));
    public static final LootItemFunctionType<FilteredFunction> FILTERED = registerFunction("filtered", new LootItemFunctionType<>(FilteredFunction.CODEC));
    public static final LootItemFunctionType<SetItemFunction> SET_ITEM = registerFunction("set_item", new LootItemFunctionType<>(SetItemFunction.CODEC));
    public static final LootItemFunctionType<SetContainerContents> SET_CONTENTS = registerFunction("set_contents", new LootItemFunctionType<>(SetContainerContents.CODEC));
    public static final LootItemFunctionType<SetContainerLootTable> SET_LOOT_TABLE = registerFunction("set_loot_table", new LootItemFunctionType<>(SetContainerLootTable.CODEC));
    public static final LootItemFunctionType<ModifyContainerContents> MODIFY_CONTENTS = registerFunction("modify_contents", new LootItemFunctionType<>(ModifyContainerContents.CODEC));
    public static final LootItemFunctionType<ReferenceFunction> REFERENCE_FUNCTION = registerFunction("reference", new LootItemFunctionType<>(ReferenceFunction.CODEC));

    // Entries
    public static final LootPoolEntryType EMPTY = registerEntry("empty", new LootPoolEntryType(EmptyLootItem.CODEC));
    public static final LootPoolEntryType ITEM = registerEntry("item", new LootPoolEntryType(LootItem.CODEC));
    public static final LootPoolEntryType LOOT_TABLE = registerEntry("loot_table", new LootPoolEntryType(NestedLootTable.CODEC));
    public static final LootPoolEntryType DYNAMIC = registerEntry("dynamic", new LootPoolEntryType(DynamicLoot.CODEC));
    public static final LootPoolEntryType TAG = registerEntry("tag", new LootPoolEntryType(TagEntry.MAP_CODEC));
    public static final LootPoolEntryType ALTERNATIVES = registerEntry("alternatives", new LootPoolEntryType(AlternativesEntry.CODEC));
    public static final LootPoolEntryType SEQUENCE_ENTRY = registerEntry("sequence", new LootPoolEntryType(SequentialEntry.CODEC));
    public static final LootPoolEntryType GROUP = registerEntry("group", new LootPoolEntryType(EntryGroup.CODEC));

    public static void bootstrap() {}

    private static LootNumberProviderType registerNumber(String id, LootNumberProviderType type) {
        return Registry.register(NUMBER_PROVIDER_TYPE, id, type);
    }
    private static LootItemConditionType registerCondition(String id, LootItemConditionType type) {
        return Registry.register(CONDITION_TYPE, id, type);
    }
    private static <T extends LootItemFunction> LootItemFunctionType<T> registerFunction(String id, LootItemFunctionType<T> type) {
        return Registry.register(FUNCTION_TYPE, id, type);
    }
    private static LootPoolEntryType registerEntry(String id, LootPoolEntryType type) {
        return Registry.register(POOL_ENTRY_TYPE, id, type);
    }
}

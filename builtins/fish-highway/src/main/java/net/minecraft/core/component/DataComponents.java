package net.minecraft.core.component;

import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.saveddata.maps.MapId;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.EnumQuality;
import net.minecraft.EnumRarity;
import java.util.List;
import net.minecraft.Item;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class DataComponents {
    private DataComponents() {}

    public record ItemLore(List<Component> lines) {
        public ItemLore {
            lines = List.copyOf(lines);
            if (lines.size() > 256) throw new IllegalArgumentException("Too many lines");
        }
    }

    public static final DataComponentType<ItemLore> LORE = synced(
            Component.CODEC.listOf(0, 256).xmap(ItemLore::new, ItemLore::lines));

    public record TooltipDisplay(boolean hideTooltip, List<Identifier> hiddenComponents) {
        public TooltipDisplay {
            hiddenComponents = List.copyOf(hiddenComponents);
            if (hiddenComponents.size() > 256) throw new IllegalArgumentException("Too many hiddenComponents");
        }
        public boolean shows(DataComponentType<?> type) {
            return !hideTooltip && (hiddenComponents.isEmpty()
                    || !hiddenComponents.contains(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type)));
        }
    }

    public static final DataComponentType<TooltipDisplay> TOOLTIP_DISPLAY = DataComponentType.<TooltipDisplay>builder()
            .persistent(RecordCodecBuilder.create(i -> i.group(
                    Codec.BOOL.optionalFieldOf("hide_tooltip", false).forGetter(TooltipDisplay::hideTooltip),
                    Identifier.CODEC.listOf(0, 256).optionalFieldOf("hidden_components", List.of()).forGetter(TooltipDisplay::hiddenComponents)).apply(i, TooltipDisplay::new)))
            .networkSynchronized(StreamCodec.composite(
                    ByteBufCodecs.BOOL, TooltipDisplay::hideTooltip,
                    ByteBufCodecs.list(Identifier.STREAM_CODEC, 256), TooltipDisplay::hiddenComponents,
                    TooltipDisplay::new)).build();

    public record CustomModelData(List<Float> floats, List<Boolean> flags, List<String> strings, List<Integer> colors) {
        public CustomModelData {
            floats = List.copyOf(floats);
            if (floats.size() > 256) throw new IllegalArgumentException("Too many floats");
            flags = List.copyOf(flags);
            if (flags.size() > 256) throw new IllegalArgumentException("Too many flags");
            strings = List.copyOf(strings);
            if (strings.size() > 256) throw new IllegalArgumentException("Too many strings");
            colors = List.copyOf(colors);
            if (colors.size() > 256) throw new IllegalArgumentException("Too many colors");
            for (float value : floats) if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite model value");
        }
    }

    public static final DataComponentType<CustomModelData> CUSTOM_MODEL_DATA = DataComponentType.<CustomModelData>builder()
            .persistent(RecordCodecBuilder.create(i -> i.group(
                    Codec.FLOAT.listOf(0, 256).optionalFieldOf("floats", List.of()).forGetter(CustomModelData::floats),
                    Codec.BOOL.listOf(0, 256).optionalFieldOf("flags", List.of()).forGetter(CustomModelData::flags),
                    Codec.STRING.listOf(0, 256).optionalFieldOf("strings", List.of()).forGetter(CustomModelData::strings),
                    Codec.INT.listOf(0, 256).optionalFieldOf("colors", List.of()).forGetter(CustomModelData::colors)).apply(i, CustomModelData::new)))
            .networkSynchronized(StreamCodec.composite(
                    ByteBufCodecs.list(StreamCodec.<Float>ofIO(java.io.DataOutput::writeFloat, java.io.DataInput::readFloat), 256), CustomModelData::floats,
                    ByteBufCodecs.list(ByteBufCodecs.BOOL, 256), CustomModelData::flags,
                    ByteBufCodecs.list(ByteBufCodecs.STRING_UTF8, 256), CustomModelData::strings,
                    ByteBufCodecs.list(ByteBufCodecs.INT, 256), CustomModelData::colors,
                    CustomModelData::new)).build();

    public static final DataComponentType<EnumRarity> RARITY = DataComponentType.<EnumRarity>builder()
            .persistent(Codec.STRING.comapFlatMap(name -> {
                try { return com.mojang.serialization.DataResult.success(EnumRarity.valueOf(name)); }
                catch (IllegalArgumentException ex) { return com.mojang.serialization.DataResult.error(() -> "Unknown rarity " + name); }
            }, EnumRarity::name))
            .networkSynchronized(ByteBufCodecs.stringUtf8(32).map(EnumRarity::valueOf, EnumRarity::name)).build();
    public static final DataComponentType<Identifier> TOOLTIP_STYLE = identifier();
    public static final DataComponentType<Identifier> ITEM_MODEL = identifier();

    private static DataComponentType<Identifier> identifier() {
        return DataComponentType.<Identifier>builder().persistent(Identifier.CODEC)
                .networkSynchronized(Identifier.STREAM_CODEC).build();
    }

    public record Food(int nutrition, float saturation, boolean canAlwaysEat) {
        public Food {
            if (nutrition < 0 || !Float.isFinite(saturation))
                throw new IllegalArgumentException("Invalid Food");
        }
        public static final Codec<Food> CODEC = net.minecraft.core.component.predicates.PredicateCodecs.record(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("nutrition").forGetter(Food::nutrition),
                Codec.FLOAT.fieldOf("saturation").forGetter(Food::saturation),
                Codec.BOOL.optionalFieldOf("can_always_eat", false).forGetter(Food::canAlwaysEat)
        ).apply(i, Food::new));
        public static final StreamCodec<StreamCodec.IO, Food> STREAM_CODEC = StreamCodec.of((io, v) -> {
            io.output().writeInt(v.nutrition);
            io.output().writeFloat(v.saturation);
            io.output().writeBoolean(v.canAlwaysEat);
        }, io -> new Food(io.input().readInt(), io.input().readFloat(), io.input().readBoolean()));
    }

    private static net.minecraft.core.HolderLookup.Provider registries() {
        return org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.currentRegistries();
    }

    private static <T> StreamCodec<StreamCodec.IO,T> registryStream(StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf,T> codec) {
        return StreamCodec.of((buf, value) -> codec.encode(buf instanceof net.minecraft.network.RegistryFriendlyByteBuf b
                ? b : new net.minecraft.network.RegistryFriendlyByteBuf(buf.output(), registries()), value),
                buf -> codec.decode(buf instanceof net.minecraft.network.RegistryFriendlyByteBuf b
                        ? b : new net.minecraft.network.RegistryFriendlyByteBuf(buf.input(), registries())));
    }

    // The same schema drives data packs, saves and bounded network frames.
    private static <T> DataComponentType<T> synced(Codec<T> codec) {
        var text = ByteBufCodecs.stringUtf8(65535);
        StreamCodec<StreamCodec.IO,T> stream = StreamCodec.of((buf, value) -> {
            var json = codec.encodeStart(net.minecraft.resources.RegistryOps.forLookup(registries()), value).getOrThrow(java.io.IOException::new);
            text.encode(buf, json.toString());
        }, buf -> codec.parse(net.minecraft.resources.RegistryOps.forLookup(registries()),
                com.google.gson.JsonParser.parseString(text.decode(buf))).getOrThrow(java.io.IOException::new));
        return DataComponentType.<T>builder().persistent(codec).networkSynchronized(stream).build();
    }

    public record Nutrients(int protein, int fats, int phytonutrients, int sugar, int insulin) {
        public Nutrients {
            if (protein < 0 || fats < 0 || phytonutrients < 0 || sugar < 0 || insulin < 0)
                throw new IllegalArgumentException("Invalid Nutrients");
        }
        public static final Codec<Nutrients> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("protein").forGetter(Nutrients::protein),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("fats").forGetter(Nutrients::fats),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("phytonutrients").forGetter(Nutrients::phytonutrients),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("sugar").forGetter(Nutrients::sugar),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("insulin").forGetter(Nutrients::insulin)
        ).apply(i, Nutrients::new));
        public static final StreamCodec<StreamCodec.IO, Nutrients> STREAM_CODEC = StreamCodec.of((io, v) -> {
            io.output().writeInt(v.protein);
            io.output().writeInt(v.fats);
            io.output().writeInt(v.phytonutrients);
            io.output().writeInt(v.sugar);
            io.output().writeInt(v.insulin);
        }, io -> new Nutrients(io.input().readInt(), io.input().readInt(), io.input().readInt(), io.input().readInt(), io.input().readInt()));
    }

    public static final DataComponentType<Food> FOOD = DataComponentType.<Food>builder()
            .persistent(Food.CODEC).networkSynchronized(Food.STREAM_CODEC).build();
    public static final DataComponentType<Consumable> CONSUMABLE = synced(Consumable.CODEC);
    public static final DataComponentType<UseRemainder> USE_REMAINDER = DataComponentType.<UseRemainder>builder()
            .persistent(UseRemainder.CODEC).networkSynchronized(UseRemainder.STREAM_CODEC).build();
    public static final DataComponentType<UseCooldown> USE_COOLDOWN = synced(UseCooldown.CODEC);
    public static final DataComponentType<MapId> MAP_ID = synced(MapId.CODEC);
    public static final DataComponentType<Integer> DYED_COLOR = integer(0, 0xffffff);
    public static final DataComponentType<String> PROFILE = name();

    private static DataComponentType<CustomData> compound() {
        return DataComponentType.<CustomData>builder().persistent(CustomData.CODEC)
                .networkSynchronized(CustomData.STREAM_CODEC).build();
    }
    public static final DataComponentType<PotionContents> POTION_CONTENTS = synced(PotionContents.CODEC);
    public static final DataComponentType<WritableBookContent> WRITABLE_BOOK_CONTENT = synced(WritableBookContent.CODEC);
    public static final DataComponentType<WrittenBookContent> WRITTEN_BOOK_CONTENT = synced(WrittenBookContent.CODEC);
    public static final DataComponentType<Fireworks> FIREWORKS = synced(Fireworks.CODEC);
    public static final DataComponentType<FireworkExplosion> FIREWORK_EXPLOSION = synced(FireworkExplosion.CODEC);
    public static final DataComponentType<MapDecorations> MAP_DECORATIONS = synced(MapDecorations.CODEC);
    public static final DataComponentType<CustomData> ENTITY_DATA = compound();
    public static final DataComponentType<CustomData> BLOCK_ENTITY_DATA = compound();
    public static final DataComponentType<BlockItemStateProperties> BLOCK_STATE = synced(BlockItemStateProperties.CODEC);


    public static final DataComponentType<Tool> TOOL = DataComponentType.<Tool>builder()
            .persistent(Tool.CODEC).networkSynchronized(registryStream(Tool.STREAM_CODEC)).build();
    public static final DataComponentType<CookingFuel> COOKING_FUEL = synced(CookingFuel.CODEC);

    public static final DataComponentType<Enchantable> ENCHANTABLE = synced(Enchantable.CODEC);
    public static final DataComponentType<Equippable> EQUIPPABLE = synced(Equippable.CODEC);
    public static final DataComponentType<DamageResistant> DAMAGE_RESISTANT = DataComponentType.<DamageResistant>builder()
            .persistent(DamageResistant.CODEC).networkSynchronized(registryStream(DamageResistant.STREAM_CODEC)).build();
    public static final DataComponentType<BlocksAttacks> BLOCKS_ATTACKS = synced(BlocksAttacks.CODEC);
    public static final DataComponentType<DeathProtection> DEATH_PROTECTION = synced(DeathProtection.CODEC);
    public static final DataComponentType<AdventureModePredicate> CAN_BREAK = synced(AdventureModePredicate.CODEC);
    public static final DataComponentType<AdventureModePredicate> CAN_PLACE_ON = synced(AdventureModePredicate.CODEC);
    public static final DataComponentType<ItemAttributeModifiers> ATTRIBUTE_MODIFIERS =
            DataComponentType.<ItemAttributeModifiers>builder().persistent(ItemAttributeModifiers.CODEC)
                    .networkSynchronized(ItemAttributeModifiers.STREAM_CODEC).build();
    public static final DataComponentType<Weapon> WEAPON = DataComponentType.<Weapon>builder()
            .persistent(Weapon.CODEC).networkSynchronized(Weapon.STREAM_CODEC).build();
    public static final DataComponentType<Repairable> REPAIRABLE = DataComponentType.<Repairable>builder()
            .persistent(Repairable.CODEC).networkSynchronized(registryStream(Repairable.STREAM_CODEC)).build();

    public static final DataComponentType<CustomData> CUSTOM_DATA = DataComponentType.<CustomData>builder()
            .persistent(CustomData.CODEC).networkSynchronized(CustomData.STREAM_CODEC).build();
    public static final DataComponentType<Component> CUSTOM_NAME = synced(Component.CODEC);
    public static final DataComponentType<Component> ITEM_NAME = synced(Component.CODEC);

    private static DataComponentType<String> name() {
        return DataComponentType.<String>builder().persistent(Codec.STRING)
                .networkSynchronized(ByteBufCodecs.STRING_UTF8).build();
    }

    public static final DataComponentType<Integer> MAX_STACK_SIZE = integer(1, 99);
    public static final DataComponentType<Integer> MAX_DAMAGE = integer(1, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> DAMAGE = integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Integer> REPAIR_COST = integer(0, Integer.MAX_VALUE);
    public static final DataComponentType<Unit> UNBREAKABLE = DataComponentType.<Unit>builder()
            .persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build();
    public static final DataComponentType<Boolean> ENCHANTMENT_GLINT_OVERRIDE = DataComponentType.<Boolean>builder()
            .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build();
    public static final DataComponentType<ItemEnchantments> ENCHANTMENTS = enchantments();
    public static final DataComponentType<ItemEnchantments> STORED_ENCHANTMENTS = enchantments();
    public record ContainerLoot(Identifier lootTable, long seed) {
        public ContainerLoot { java.util.Objects.requireNonNull(lootTable); }
    }

    public static final DataComponentType<ContainerLoot> CONTAINER_LOOT = DataComponentType.<ContainerLoot>builder()
            .persistent(RecordCodecBuilder.create(i -> i.group(
                    Identifier.CODEC.fieldOf("loot_table").forGetter(ContainerLoot::lootTable),
                    Codec.LONG.optionalFieldOf("seed", 0L).forGetter(ContainerLoot::seed)
            ).apply(i, ContainerLoot::new)))
            .networkSynchronized(StreamCodec.composite(Identifier.STREAM_CODEC, ContainerLoot::lootTable,
                    ByteBufCodecs.LONG, ContainerLoot::seed, ContainerLoot::new)).build();

    public static final DataComponentType<ItemContainerContents> CONTAINER = DataComponentType.<ItemContainerContents>builder()
            .persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC).build();

    static DataComponentType<Integer> integer(int min, int max) {
        return DataComponentType.<Integer>builder().persistent(Codec.intRange(min, max))
                .networkSynchronized(ByteBufCodecs.VAR_INT).build();
    }

    static DataComponentType<Unit> flag() {
        return DataComponentType.<Unit>builder().persistent(Codec.BOOL
                .validate(value -> value ? com.mojang.serialization.DataResult.success(true)
                        : com.mojang.serialization.DataResult.error(() -> "Remove a flag instead of setting false"))
                .xmap(value -> Unit.INSTANCE, unit -> true))
                .networkSynchronized(StreamCodec.of((io, value) -> {}, io -> Unit.INSTANCE)).build();
    }

    private static DataComponentType<ItemEnchantments> enchantments() {
        return DataComponentType.<ItemEnchantments>builder().persistent(ItemEnchantments.CODEC)
                .networkSynchronized(ItemEnchantments.STREAM_CODEC).build();
    }

    static void definitions(java.util.function.BiConsumer<String, DataComponentType<?>> define) {
        define.accept("minecraft:attribute_modifiers", ATTRIBUTE_MODIFIERS);
        define.accept("minecraft:enchantable", ENCHANTABLE);
        define.accept("minecraft:equippable", EQUIPPABLE);
        define.accept("minecraft:damage_resistant", DAMAGE_RESISTANT);
        define.accept("minecraft:blocks_attacks", BLOCKS_ATTACKS);
        define.accept("minecraft:death_protection", DEATH_PROTECTION);
        define.accept("minecraft:can_break", CAN_BREAK);
        define.accept("minecraft:can_place_on", CAN_PLACE_ON);
        define.accept("minecraft:weapon", WEAPON);
        define.accept("minecraft:potion_contents", POTION_CONTENTS);
        define.accept("minecraft:writable_book_content", WRITABLE_BOOK_CONTENT);
        define.accept("minecraft:written_book_content", WRITTEN_BOOK_CONTENT);
        define.accept("minecraft:fireworks", FIREWORKS);
        define.accept("minecraft:firework_explosion", FIREWORK_EXPLOSION);
        define.accept("minecraft:map_decorations", MAP_DECORATIONS);
        define.accept("minecraft:entity_data", ENTITY_DATA);
        define.accept("minecraft:block_entity_data", BLOCK_ENTITY_DATA);
        define.accept("minecraft:block_state", BLOCK_STATE);
        define.accept("minecraft:food", FOOD);
        define.accept("minecraft:consumable", CONSUMABLE);
        define.accept("minecraft:use_remainder", USE_REMAINDER);
        define.accept("minecraft:use_cooldown", USE_COOLDOWN);
        define.accept("minecraft:map_id", MAP_ID);
        define.accept("minecraft:dyed_color", DYED_COLOR);
        define.accept("minecraft:profile", PROFILE);
        define.accept("minecraft:lore", LORE);
        define.accept("minecraft:rarity", RARITY);
        define.accept("minecraft:tooltip_display", TOOLTIP_DISPLAY);
        define.accept("minecraft:tooltip_style", TOOLTIP_STYLE);
        define.accept("minecraft:item_model", ITEM_MODEL);
        define.accept("minecraft:custom_model_data", CUSTOM_MODEL_DATA);
        define.accept("minecraft:tool", TOOL);
        define.accept("minecraft:cooking_fuel", COOKING_FUEL);
        define.accept("minecraft:repairable", REPAIRABLE);
        define.accept("minecraft:custom_data", CUSTOM_DATA);
        define.accept("minecraft:custom_name", CUSTOM_NAME);
        define.accept("minecraft:item_name", ITEM_NAME);
        define.accept("minecraft:max_stack_size", MAX_STACK_SIZE);
        define.accept("minecraft:max_damage", MAX_DAMAGE);
        define.accept("minecraft:damage", DAMAGE);
        define.accept("minecraft:repair_cost", REPAIR_COST);
        define.accept("minecraft:unbreakable", UNBREAKABLE);
        define.accept("minecraft:enchantment_glint_override", ENCHANTMENT_GLINT_OVERRIDE);
        define.accept("minecraft:enchantments", ENCHANTMENTS);
        define.accept("minecraft:stored_enchantments", STORED_ENCHANTMENTS);
        define.accept("minecraft:container_loot", CONTAINER_LOOT);
        define.accept("minecraft:container", CONTAINER);
        MiteDataComponents.definitions(define);
    }

    private static final class Names {
        static final java.util.Map<DataComponentType<?>, Identifier> IDS = new java.util.IdentityHashMap<>();
        static {
            definitions((id, type) -> IDS.put(type, Identifier.parse(id)));
        }
    }

    public static Identifier nameOf(DataComponentType<?> type) {
        if (type.declaredId() != null) return type.declaredId();
        var builtin = Names.IDS.get(type);
        return builtin != null ? builtin : BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
    }

    public static void bootstrap() {
        definitions((id, type) -> Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, type));
    }

    public static DataComponentMap defaults(Item item, DataComponentMap declared) {
        var builder = DataComponentMap.builder()
                .set(REPAIR_COST, !item.isChainMail() && item.hasRepairCost() ? item.getRepairCost() : 0).set(ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (item == Item.enchantedBook)
            builder.set(STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).set(ENCHANTMENT_GLINT_OVERRIDE, true);
        if (item instanceof net.minecraft.ItemArmor armor)
            builder.set(EQUIPPABLE, new Equippable(EquipmentSlot.fromArmorType(armor.armorType)));
        else if (item == Item.skull || net.minecraft.Block.pumpkin != null && item.itemID == net.minecraft.Block.pumpkin.blockID)
            builder.set(EQUIPPABLE, new Equippable(EquipmentSlot.HEAD));
        if (item.getItemEnchantability() > 0) builder.set(ENCHANTABLE, new Enchantable(item.getItemEnchantability()));
        if (item.isDamageable())
            builder.set(MAX_DAMAGE, item.getMaxDamage(EnumQuality.average)).set(DAMAGE, 0);
        if (item.hasQuality()) builder.set(MiteDataComponents.QUALITY, item.getDefaultQuality());
        if (item instanceof net.minecraft.ItemMap) builder.set(MAP_ID, new MapId(0));
        else if (item.getHasSubtypes()) builder.set(MiteDataComponents.SUBTYPE, 0);
        var sample = new net.minecraft.ItemStack(item);
        addVariantDefaults(builder, item, sample, 0);
        if (item instanceof net.minecraft.ItemTool tool) {
            builder.set(TOOL, new Tool(List.of(), Math.max(1, tool.getMaterialHarvestEfficiency()), 1, true));
            builder.set(WEAPON, new Weapon(Math.max(0, Math.round(tool.getBaseDecayRateForAttackingEntity(sample))),
                    tool instanceof net.minecraft.ItemAxe ? 5 : 0));
        }
        if (item.getMeleeDamageBonus() != 0)
            builder.set(MiteDataComponents.MELEE_DAMAGE_BONUS, item.getMeleeDamageBonus());
        return builder.addAll(declared).build();
    }

    /** Only these defaults are recomputed when an R196 stack changes subtype. */
    public static final java.util.Set<DataComponentType<?>> VARIANT_COMPONENTS = java.util.Set.of(
            MAX_STACK_SIZE, FOOD, CONSUMABLE, MiteDataComponents.NUTRITION, USE_REMAINDER, COOKING_FUEL, POTION_CONTENTS);

    public static void addVariantDefaults(DataComponentMap.Builder builder, Item item, net.minecraft.ItemStack sample, int subtype) {
        if (item instanceof net.minecraft.ItemPotion) builder.set(POTION_CONTENTS, PotionContents.base(subtype));
        builder.set(MAX_STACK_SIZE, item.getItemStackLimit(subtype, 0));
        if (item.isIngestable(subtype)) {
            int duration = item.getMaxItemUseDuration(sample);
            builder.set(CONSUMABLE, new Consumable(duration > 0 ? duration / 20f : 1.6f,
                    item.isDrinkable(subtype) ? ItemUseAnimation.DRINK : ItemUseAnimation.EAT));
            if (item instanceof net.minecraft.ItemFood || item.getNutrition() > 0 || item.getSatiation(null) > 0) {
                builder.set(FOOD, new Food(Math.max(0, item.getNutrition()), Math.max(0, item.getSatiation(null)), item.isAlwaysEdible()));
                builder.set(MiteDataComponents.NUTRITION, new Nutrients(Math.max(0, item.getProtein()),
                        Math.max(0, item.getEssentialFats()), Math.max(0, item.getPhytonutrients()),
                        Math.max(0, item.getSugarContent()), Math.max(0, item.getInsulinResponse())));
            }
            var remainder = item.getItemProducedOnItemUseFinish();
            if (remainder != null && BuiltInRegistries.ITEM.getKeyOrNull(remainder) != null)
                builder.set(USE_REMAINDER, new UseRemainder(BuiltInRegistries.ITEM.getKey(remainder)));
        }
        int burn = item.getBurnTime(sample);
        if (burn > 0) builder.set(COOKING_FUEL, new CookingFuel(burn, 1));
    }

    public static int capacity(int base, EnumQuality quality) {
        return base == 0 || quality == null || quality.isAverage() ? base
                : Math.max(1, Math.round(base * quality.getDurabilityModifier()));
    }

    public static void validate(Item item, DataComponentMap map) {
        MiteDataComponents.validate(map);
        if (map.has(CONTAINER) && map.has(CONTAINER_LOOT))
            throw new IllegalArgumentException("Cannot combine inventory and pending loot");
        int color = map.getOrDefault(DYED_COLOR, 0);
        if (color < 0 || color > 0xffffff) throw new IllegalArgumentException("Invalid color");
        if (map.has(USE_REMAINDER) && BuiltInRegistries.ITEM.getOptional(map.get(USE_REMAINDER).id()).isEmpty())
            throw new IllegalArgumentException("Unknown use remainder " + map.get(USE_REMAINDER));
        if (item instanceof net.minecraft.ItemMap && map.has(MiteDataComponents.SUBTYPE))
            throw new IllegalArgumentException("Map subtype is represented by map_id");
        if (map.has(MAP_ID) && !(item instanceof net.minecraft.ItemMap))
            throw new IllegalArgumentException("Map id on non-map");
        if (map.has(WRITTEN_BOOK_CONTENT) && map.has(WRITABLE_BOOK_CONTENT))
            throw new IllegalArgumentException("A book cannot be both signed and editable");
        org.moddedmite.fishloader.builtin.highway.game.item.StackPayloads.validate(map);
        int limit = map.getOrDefault(MAX_STACK_SIZE, 1);
        if (limit < 1 || limit > 99) throw new IllegalArgumentException("Invalid stack size " + limit);
        if (map.getOrDefault(REPAIR_COST, 0) < 0) throw new IllegalArgumentException("Negative repair cost");
        var quality = map.get(MiteDataComponents.QUALITY);
        if (quality != null && (!item.hasQuality() || quality.isHigherThan(item.getMaxQuality())))
            throw new IllegalArgumentException("Unsupported quality " + quality);
        int subtype = map.getOrDefault(MiteDataComponents.SUBTYPE, 0);
        if (subtype < 0 || subtype > Short.MAX_VALUE) throw new IllegalArgumentException("Invalid subtype " + subtype);
        Integer max = map.get(MAX_DAMAGE);
        if (max == null) {
            if (map.has(DAMAGE)) throw new IllegalArgumentException("Damage requires max_damage");
            return;
        }
        if (max <= 0 || (limit > 1 && (!item.isDamageable() || limit > item.getItemStackLimit(subtype, 0))))
            throw new IllegalArgumentException("Invalid max_damage or stack limit for damageable item");
        int damage = map.getOrDefault(DAMAGE, 0);
        if (damage < 0 || damage > capacity(max, quality))
            throw new IllegalArgumentException("Invalid damage " + damage);
    }
}

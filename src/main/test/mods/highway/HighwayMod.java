package example;

import net.minecraft.world.item.enchantment.*;
import net.minecraft.core.HolderLookup;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemInstance;

import net.neoforged.neoforge.common.tooltip.TooltipContext;
import net.neoforged.neoforge.common.tooltip.TooltipLocation;
import net.neoforged.neoforge.event.RegisterTooltipAppendersEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.Attribute;
import net.minecraft.RangedAttribute;
import net.minecraft.Damage;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.commands.Commands;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MiteDataComponents;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.PatchedDataComponentMap;
import static net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.fabricmc.api.ModInitializer;
import net.minecraft.Block;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ToolUseContext;
import net.neoforged.neoforge.common.ToolUseResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.EntityList;
import net.minecraft.EntityItem;
import net.minecraft.EntitySnowball;
import net.minecraft.NBTTagCompound;
import net.minecraft.CompressedStreamTools;
import net.minecraft.nbt.NbtOps;
import net.minecraft.TileEntity;
import net.minecraft.World;
import net.minecraft.Enchantment;
import net.minecraft.EnumRarity;
import net.minecraft.CreativeTabs;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import static net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.Item;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.transfer.fluid.*;
import net.neoforged.neoforge.transfer.item.*;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.level.material.*;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.transfer.fluid.RegisterFluidBucketsEvent;
import net.minecraft.ItemBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.world.level.block.WorkbenchBlock;
import net.minecraft.world.level.block.WorkbenchTier;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.StrongboxBlock;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.world.chunk.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;
import static net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT;

/** Compiled only against the packaged loader and the local enhanced game jar. */
import net.minecraft.core.particles.*;

public final class HighwayMod implements ModInitializer {
    private static final Identifier ORE = Identifier.parse("example:copper_ore");
    private static final CopperOre COPPER_ORE = Highway.registerBlock(Highway.blockKey(ORE), CopperOre::new);
    private static final Identifier INGOT = Identifier.parse("example:copper_ingot");
    private static final Ingot COPPER_INGOT = Highway.registerItem(INGOT, Ingot::new);

    private static final ItemAbility ADJUST = ItemAbility.get("example:adjust");
    private static final DataComponentType<Boolean> MAINTENANCE = Registry.register(DATA_COMPONENT_TYPE,
            "example:maintenance", DataComponentType.<Boolean>builder().persistent(Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).syncToTracking().copyOnDeath().build());

    private static final DataComponentType<Integer> LEVEL = Registry.register(DATA_COMPONENT_TYPE,
            "example:level", DataComponentType.<Integer>builder().persistent(Codec.intRange(1, 10)).build());

    private record MaterialRequirement(HolderSet<Item> input, int count) {
        static final MapCodec<MaterialRequirement> CODEC = RecordCodecBuilder.mapCodec(instance ->
                instance.group(
                        RegistryCodecs.holderSet(Registries.ITEM)
                                .fieldOf("input").forGetter(MaterialRequirement::input),
                        Codec.intRange(1, 64).fieldOf("count").forGetter(MaterialRequirement::count)
                ).apply(instance, MaterialRequirement::new));
    }

    private static final DataComponentType<MaterialRequirement> MATERIAL = Registry.register(DATA_COMPONENT_TYPE,
            "example:material", DataComponentType.<MaterialRequirement>builder()
                    .persistent(MaterialRequirement.CODEC.codec()).build());

    private static final DataComponentType<Integer> TEMP = Registry.register(DATA_COMPONENT_TYPE,
            "example:temp", DataComponentType.<Integer>builder().networkSynchronized(
                    net.minecraft.network.codec.StreamCodec.ofIO(java.io.DataOutput::writeInt, java.io.DataInput::readInt)).build());

    private static void rejectComponent(Runnable action, String path) {
        try {
            action.run();
            throw new AssertionError("Accepted invalid component " + path);
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains(path)) throw expected;
        }
    }

    private static void verifyComponentStorage(MaterialRequirement rule) {
        var stack = new ItemStack(ITEM.getValueOrThrow(Identifier.parse("example:chip")), 2);
        var legacy = stack.writeToNBT(new NBTTagCompound());
        if (legacy.hasKey("components")) throw new AssertionError("Persisted default");
        stack.set(LEVEL, 3);
        stack.set(MATERIAL, rule);
        stack.set(TEMP, 7);
        var tag = stack.writeToNBT(new NBTTagCompound());
        var saved = CompressedStreamTools.decompress(CompressedStreamTools.compress(tag));
        var restored = ItemStack.loadItemStackFromNBT(saved);
        if (restored.has(TEMP) || restored.get(LEVEL) != 3 || !rule.equals(restored.get(MATERIAL)) || restored.stackSize != 2) {
            throw new AssertionError("Lost persistent component " + saved);
        }
        restored.readFromNBT(legacy);
        if (restored.get(LEVEL) != 1 || restored.has(MATERIAL)) throw new AssertionError("Leaked overrides");
        stack.remove(LEVEL);
        var removed = stack.writeToNBT(new NBTTagCompound());
        if (ItemStack.loadItemStackFromNBT(removed).has(LEVEL)) throw new AssertionError("Lost removal");
        removed.getCompoundTag("components").setInteger("example:level", 3);
        rejectComponent(() -> ItemStack.loadItemStackFromNBT(removed), "example:level");
        removed.getCompoundTag("components").removeTag("example:level");
        removed.getCompoundTag("components").setInteger("!example:level", 1);
        rejectComponent(() -> ItemStack.loadItemStackFromNBT(removed), "!example:level");
        removed.setString("components", "invalid");
        rejectComponent(() -> ItemStack.loadItemStackFromNBT(removed), "components");
        var values = saved.getCompoundTag("components");
        values.setInteger("example:level", 11);
        rejectComponent(() -> ItemStack.loadItemStackFromNBT(saved), "example:level");
        values.removeTag("example:level");
        values.setInteger("missing:unknown", 1);
        rejectComponent(() -> ItemStack.loadItemStackFromNBT(saved), "missing:unknown");
        stack.set(LEVEL, 0);
        rejectComponent(() -> stack.writeToNBT(new NBTTagCompound()), "example:level");
        var list = Codec.LONG.listOf();
        var numbers = java.util.List.of(Long.MAX_VALUE, Long.MIN_VALUE);
        var nbt = list.encodeStart(NbtOps.INSTANCE, numbers).getOrThrow();
        if (!numbers.equals(list.parse(NbtOps.INSTANCE, nbt).getOrThrow())) throw new AssertionError("NBT longs");
    }

    private static void verifyEquipmentComponents(Item chip) {
        var stack = new ItemStack(chip);
        var key = net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT.getKey(net.minecraft.Enchantment.sharpness);
        var extra = Identifier.parse("example:unloaded");
        var mixed = ItemEnchantments.EMPTY.with(key, 2).with(extra, 4);
        var slot = net.minecraft.world.entity.EquipmentSlot.HEAD;
        var modifiers = net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, Identifier.parse("example:life"),
                        3.0, net.minecraft.world.item.component.ItemAttributeModifiers.Operation.ADD_VALUE, slot).build();
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers);
        stack.set(DataComponents.EQUIPPABLE, new net.minecraft.world.item.equipment.Equippable(slot));
        stack.set(DataComponents.ENCHANTABLE, new net.minecraft.world.item.enchantment.Enchantable(10));
        stack.set(DataComponents.WEAPON, new net.minecraft.world.item.component.Weapon(2, 0));
        stack.set(MiteDataComponents.MELEE_DAMAGE_BONUS, 6f);
        stack.set(DataComponents.REPAIRABLE, new net.minecraft.world.item.enchantment.Repairable(
                net.minecraft.core.HolderSet.direct(ITEM.wrapAsHolder(chip))));
        stack.set(DataComponents.ENCHANTMENTS, mixed);
        var saved = stack.writeToNBT(new NBTTagCompound());
        if (saved.getCompoundTag("tag").hasKey("ench")) throw new AssertionError("Duplicated native enchantments");
        var copy = ItemStack.loadItemStackFromNBT(saved);
        if (copy.getEnchantmentLevel(NATIVE_ENCHANTMENT.wrapAsHolder(net.minecraft.Enchantment.sharpness)) != 2
                || !mixed.equals(copy.get(DataComponents.ENCHANTMENTS))
                || net.minecraft.EntityLiving.getEquipmentPosition(copy) != slot.index()
                || copy.getMeleeDamageBonus() != 6 || copy.getAttributeModifiers().isEmpty()
                || !copy.get(DataComponents.REPAIRABLE).isValidRepairItem(stack)
                || !copy.getEquipmentModifiers().equals(modifiers)
                || EnchantmentHelper.adjustedPower(30, copy) != 18)
            throw new AssertionError("Equipment component behavior");
        copy.clearEnchantTagList();
        if (!copy.get(DataComponents.ENCHANTMENTS).equals(mixed.with(key, 0)))
            throw new AssertionError("Native clear lost unresolved component entries");
        var book = new ItemStack(Item.enchantedBook);
        if (!EnchantmentHelper.canStoreEnchantments(book) || EnchantmentHelper.hasAnyEnchantments(book)
                || !book.getOrDefault(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false))
            throw new AssertionError("Enchanted book defaults");
        EnchantmentHelper.setEnchantments(book, mixed);
        var sharpness = NATIVE_ENCHANTMENT.wrapAsHolder(net.minecraft.Enchantment.sharpness);
        var updated = EnchantmentHelper.updateEnchantments(book, levels -> levels.upgrade(sharpness, 3));
        if (!updated.equals(mixed.with(key, 3)) || !updated.equals(EnchantmentHelper.getEnchantmentsForCrafting(book))
                || EnchantmentHelper.getTagEnchantmentLevel(sharpness, book) != 0)
            throw new AssertionError("Stored and active enchantments or unresolved entries");
        EnchantmentHelper.setEnchantments(book, mixed);
        if (book.getStoredEnchantmentTagList().tagCount() != 1 || !book.copy().get(DataComponents.STORED_ENCHANTMENTS).equals(mixed))
            throw new AssertionError("Mixed book projection");
        try {
            var bytes = new java.io.ByteArrayOutputStream();
            net.minecraft.Packet.writeItemStack(stack, new java.io.DataOutputStream(bytes));
            var received = net.minecraft.Packet.readItemStack(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(bytes.toByteArray())));
            if (!received.getComponentsPatch().equals(stack.getComponentsPatch()))
                throw new AssertionError("Equipment sync");
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }

    private static void verifyMiteComponents(Item chip) {
        var tool = new ItemStack(chip);
        var stone = net.minecraft.Block.stone;
        var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(stone);
        var profile = new net.minecraft.world.item.component.Tool(java.util.List.of(
                net.minecraft.world.item.component.Tool.Rule.minesAndDrops(net.minecraft.core.HolderSet.direct(
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(key).orElseThrow()), 7.5F)), 1, 2, true);
        tool.applyComponents(DataComponentPatch.builder().set(DataComponents.TOOL, profile)
                .set(MiteDataComponents.MATERIAL, Material.iron)
                .set(MiteDataComponents.HARVEST_LEVEL, 25)
                .set(MiteDataComponents.CRAFTING_DIFFICULTY, 123F)
                .set(DataComponents.COOKING_FUEL, new net.minecraft.world.item.component.CookingFuel(43000, 1))
                .set(MiteDataComponents.FURNACE_FUEL, 3)
                .set(MiteDataComponents.SMELTING_TICKS, 42)
                .set(MiteDataComponents.MINIMUM_HEAT, 3).build());
        var copy = ItemStack.loadItemStackFromNBT(tool.writeToNBT(new NBTTagCompound()));
        if (!copy.hasMaterial(Material.iron) || copy.getMaterialForRepairs() != Material.iron
                || copy.getStrVsBlock(stone, 0) != 7.5F) throw new AssertionError("Stack tool properties");
        var pick = new ItemStack(Item.pickaxeIron);
        pick.set(DataComponents.TOOL, profile);
        pick.set(MiteDataComponents.HARVEST_LEVEL, 25);
        if (pick.getStrVsBlock(stone, 0) != 7.5F) throw new AssertionError("Native tool component");
        pick.remove(DataComponents.TOOL);
        if (pick.getStrVsBlock(stone, 0) != 0) throw new AssertionError("Removed pickaxe tool still harvests");
        pick.resetComponent(DataComponents.TOOL);
        if (pick.getStrVsBlock(stone, 0) <= 0) throw new AssertionError("Native harvest did not return");
        var repairBase = new ItemStack(Item.pickaxeIron);
        repairBase.setItemDamage(12);
        repairBase.set(DataComponents.REPAIR_COST, 3);
        repairBase.set(DataComponents.REPAIRABLE, new net.minecraft.world.item.enchantment.Repairable(
                net.minecraft.core.HolderSet.direct(ITEM.wrapAsHolder(Item.stick))));
        var repair = new MiteRules.Repair(repairBase, new ItemStack(Item.stick), null, null);
        if (!repair.material(false) || new MiteRules.Repair(repairBase, new ItemStack(Item.clay), null, null).material(true))
            throw new AssertionError("Repair material override");
        repairBase.set(MiteDataComponents.REPAIR_AMOUNT, 5);
        if (repair.finish(repairBase.copy()).getItemDamage() != 7 || repairBase.getItemDamage() != 12)
            throw new AssertionError("Repair result changed base or ignored amount");
        repairBase.set(MiteDataComponents.REPAIR_AMOUNT, 0);
        if (repair.finish(repairBase.copy()) != null) throw new AssertionError("Repair with no durability gain");
        var raw = new net.minecraft.CraftingResult(copy, 30, null, null);
        if (new MiteRules.Craft(null, null, raw, copy).difficulty(null) != 123F)
            throw new AssertionError("Crafting difficulty");
        var furnace = new net.minecraft.TileEntityFurnace();
        if (furnace.getItemBurnTime(copy) != 43000 || furnace.getItemHeatLevel(copy) != 3
                || MiteRules.minimumHeat(copy, 1) != 3
                || new net.minecraft.world.item.crafting.SmeltingContext(copy, 3, null, null, 64).cookingTicks() != 42)
            throw new AssertionError("Stack furnace properties");
        copy.set(DataComponents.COOKING_FUEL, new net.minecraft.world.item.component.CookingFuel(0, 1));
        if (furnace.getItemHeatLevel(copy) != 0 || furnace.getItemBurnTime(copy) != 0)
            throw new AssertionError("Disabled component fuel");
    }

    private static void verifyStackComponents(Item chip) {
        verifyMiteComponents(chip);
        verifyEquipmentComponents(chip);
        verifyConsumables(chip);
        verifyPresentation(chip);
        var foodOnly = new ItemStack(chip);
        foodOnly.set(DataComponents.FOOD, new DataComponents.Food(1, 2, true));
        if (foodOnly.isIngestable()) throw new AssertionError("Nutrition enabled use without a consumable");
        foodOnly.set(DataComponents.CONSUMABLE, new net.minecraft.world.item.component.Consumable(0, net.minecraft.world.item.ItemUseAnimation.DRINK));
        if (!foodOnly.isIngestable() || foodOnly.getMaxItemUseDuration() != 0)
            throw new AssertionError("Instant drink did not activate");
        foodOnly.remove(DataComponents.CONSUMABLE);
        if (foodOnly.isIngestable()) throw new AssertionError("Nutrition restored removed use");
        var bread = new ItemStack(Item.bread);
        if (!bread.has(DataComponents.FOOD) || !bread.has(DataComponents.CONSUMABLE)
                || !bread.has(MiteDataComponents.NUTRITION)) throw new AssertionError("Missing native meal");
        bread.remove(DataComponents.FOOD);
        bread.remove(DataComponents.CONSUMABLE);
        var savedBread = ItemStack.loadItemStackFromNBT(bread.writeToNBT(new NBTTagCompound()));
        if (savedBread.isIngestable() || savedBread.getNutrition() != 0 || savedBread.getMaxItemUseDuration() != 0)
            throw new AssertionError("Native meal returned after component removal");
        var pick = new ItemStack(Item.pickaxeIron);
        if (!pick.has(DataComponents.TOOL) || !pick.has(DataComponents.WEAPON)) throw new AssertionError("Missing native tool");
        pick.remove(MiteDataComponents.MELEE_DAMAGE_BONUS);
        if (pick.getMeleeDamageBonus() != 0) throw new AssertionError("Native attack returned");
        var probe = new ItemStack(chip);
        if (probe.get(DataComponents.MAX_STACK_SIZE) != chip.getItemStackLimit(0, 0))
            throw new AssertionError("Missing generated stack limit");
        probe.applyComponents(DataComponentPatch.builder().set(DataComponents.MAX_STACK_SIZE, 1)
                .set(DataComponents.MAX_DAMAGE, 100).set(DataComponents.DAMAGE, 20).build());
        if (probe.getMaxStackSize() != 1 || probe.getMaxDamage() != 100 || probe.getItemDamage() != 20)
            throw new AssertionError("Component values not visible to R196");
        probe.setItemDamage(25);
        probe.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("组件测试"));
        probe.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
        probe.stackTagCompound.setInteger("nestedEdit", 42);
        var root = probe.writeToNBT(new NBTTagCompound());
        if (root.hasKey("tag") || !root.getCompoundTag("components").hasKey("minecraft:custom_name")
                || !root.getCompoundTag("components").hasKey("minecraft:custom_data"))
            throw new AssertionError("Split stack persistence");
        var restored = ItemStack.loadItemStackFromNBT(root);
        if (!restored.has(DataComponents.UNBREAKABLE) || restored.getItemDamage() != 25
                || restored.getMaxDamage() != 100 || !restored.getDisplayName().equals("组件测试")
                || restored.get(DataComponents.CUSTOM_DATA).copyTag().getInteger("nestedEdit") != 42
                || restored.copy().get(DataComponents.DAMAGE) != 25)
            throw new AssertionError("Component stack round trip");
        var variant = new ItemStack(Item.potion, 1, 8194);
        variant.remove(MiteDataComponents.SUBTYPE);
        var savedVariant = ItemStack.loadItemStackFromNBT(variant.writeToNBT(root));
        if (savedVariant.has(MiteDataComponents.SUBTYPE) || savedVariant.has(DataComponents.CUSTOM_NAME)
                || savedVariant.has(DataComponents.CUSTOM_DATA)) throw new AssertionError("Stale stack projection");
        try {
            var bytes = new java.io.ByteArrayOutputStream();
            var out = new java.io.DataOutputStream(bytes);
            net.minecraft.Packet.writeItemStack(variant, out);
            net.minecraft.Packet.writeItemStack(probe, out);
            var in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()));
            if (net.minecraft.Packet.readItemStack(in).has(MiteDataComponents.SUBTYPE)
                    || !net.minecraft.Packet.readItemStack(in).getComponentsPatch().equals(probe.getComponentsPatch())
                    || in.available() != 0) throw new AssertionError("Stack framing or removal lost");
        } catch (java.io.IOException ex) { throw new AssertionError(ex); }
        var before = probe.getComponentsPatch();
        try {
            probe.applyComponents(DataComponentPatch.builder().set(DataComponents.REPAIR_COST, 3)
                    .set(DataComponents.DAMAGE, 101).build());
            throw new AssertionError("Accepted excessive damage");
        } catch (IllegalArgumentException expected) {
            if (!before.equals(probe.getComponentsPatch())) throw new AssertionError("Partial component update");
        }
        var stack = new ItemStack(chip, 4);
        if (chip.get(LEVEL) != 1 || stack.get(LEVEL) != 1 || stack.set(LEVEL, 3) != 1) {
            throw new AssertionError("Missing component defaults");
        }
        var copy = stack.copy();
        if (!ItemStack.areItemStacksEqual(stack, copy) || copy.get(LEVEL) != 3) {
            throw new AssertionError("Lost components on copy");
        }
        copy.remove(LEVEL);
        if (copy.has(LEVEL) || stack.get(LEVEL) != 3 || ItemStack.areItemStacksEqual(stack, copy)) {
            throw new AssertionError("Component isolation or equality");
        }
        var part = stack.splitStack(2);
        if (part.get(LEVEL) != 3 || part.stackSize != 2 || stack.stackSize != 2) {
            throw new AssertionError("Lost components on split");
        }
        part.set(LEVEL, 1);
        if (!part.getComponentsPatch().isEmpty() || stack.get(LEVEL) != 3
                || ItemStack.areItemStacksEqual(stack, part, false)) throw new AssertionError("Unsafe merge");
        var first = new EntityItem(null);
        var second = new EntityItem(null);
        first.setEntityItemStack(stack.copy());
        second.setEntityItemStack(part.copy());
        if (first.combineItems(second)) throw new AssertionError("Merged different component values");
        second.getEntityItem().applyComponents(stack.getComponentsPatch());
        if (!first.combineItems(second) || second.getEntityItem().stackSize != 4) {
            throw new AssertionError("Matching drops failed to merge");
        }
        copy.copyOver(part);
        if (part.has(LEVEL)) throw new AssertionError("Lost removal on copyOver");
        new ItemStack(chip).copyOver(part);
        if (part.get(LEVEL) != 1 || chip.get(LEVEL) != 1 || new ItemStack(Item.ingotCopper).has(LEVEL)) {
            throw new AssertionError("Stale or leaked components");
        }
    }

    private static final DataComponentType<java.util.List<ConditionalEffect<LevelBasedValue>>> SAMPLE =
            EnchantmentEffectComponents.conditional(LevelBasedValue.CODEC);

    static void verifyEnchantments() {
        var json = JsonParser.parseString("""
                {"description":"enchantment.example.test","supported_items":"example:chip",
                 "weight":2,"min_cost":{"base":1,"per_level_above_first":10},
                 "max_cost":{"base":100,"per_level_above_first":10},"anvil_cost":2,"max_level":3,"slots":["mainhand"],
                 "effects":{"example:sample":[{"effect":{"type":"minecraft:linear","base":1,"per_level_above_first":2}}]}}
                """);
        var codec = EnchantmentDefinition.CODEC;
        var ops = HolderLookup.Provider.create(net.minecraft.core.registries.BuiltInRegistries.ITEM).jsonOps();
        var def = codec.parse(ops, json).getOrThrow();
        if (def.levelForCost(20) != 2 || def.levelForCost(21) != 3 || def.levelForCost(121) != 0
                || def.anvilCost() != 2 || def.weight() != 2)
            throw new AssertionError("Enchantment costs");
        var invalid = json.deepCopy().getAsJsonObject();
        invalid.addProperty("rarity", "rare");
        if (codec.parse(ops, invalid).result().isPresent()) throw new AssertionError("Accepted legacy rarity");
        invalid.remove("rarity");
        invalid.addProperty("max_level", 256);
        if (codec.parse(ops, invalid).result().isPresent()) throw new AssertionError("Accepted level 256");
        var encoded = codec.encodeStart(ops, def).getOrThrow();
        if (codec.parse(ops, encoded).getOrThrow().effects().get(SAMPLE).getFirst().effect().calculate(3) != 5)
            throw new AssertionError("Effect codec");
        var registry = new net.minecraft.core.MappedRegistry<>(Registries.ENCHANTMENT);
        var id = Identifier.parse("example:test");
        Registry.register(registry, id, def);
        var lookup = HolderLookup.Provider.create(registry.freeze());
        var stack = new ItemStack(ITEM.getValueOrThrow(Identifier.parse("example:chip")));
        var raw = ItemEnchantments.EMPTY.with(id, 5);
        EnchantmentHelper.setDataEnchantments(stack, false, raw);
        EnchantmentHelper.setDataEnchantments(stack, true, raw.with(id, 1));
        var copy = ItemStack.loadItemStackFromNBT(stack.copy().writeToNBT(new NBTTagCompound()));
        if (EnchantmentHelper.getLevel(lookup, copy, id) != 3
                || EnchantmentHelper.getAllLevels(lookup, copy).get(id) != 3
                || EnchantmentHelper.getLevel(HolderLookup.Provider.EMPTY, copy, id) != 0
                || !EnchantmentHelper.getDataEnchantments(copy, false).equals(raw)
                || EnchantmentHelper.getDataEnchantments(copy, true).level(id) != 1)
            throw new AssertionError("Data enchantment levels");
    }

    private static <T> T throughWire(net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf,T> codec, T value) {
        var provider = net.minecraft.core.HolderLookup.Provider.builtins();
        var bytes = new java.io.ByteArrayOutputStream();
        try {
            codec.encode(new net.minecraft.network.RegistryFriendlyByteBuf(new java.io.DataOutputStream(bytes), provider), value);
            var input = new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()));
            var result = codec.decode(new net.minecraft.network.RegistryFriendlyByteBuf(input, provider));
            if (input.available() != 0) throw new AssertionError("Trailing data");
            return result;
        } catch (java.io.IOException ex) { throw new AssertionError(ex); }
    }

    private static void verifyIngredientWire(Ingredient custom) {
        var provider = HolderLookup.Provider.builtins();
        var plain = Ingredient.of(Item.stick);
        var nested = CompoundIngredient.of(plain, custom);
        var codec = Ingredient.CONTENTS_STREAM_CODEC;
        var optional = Ingredient.OPTIONAL_CONTENTS_STREAM_CODEC;
        for (var connection : ConnectionType.values()) {
            try {
                var bytes = new java.io.ByteArrayOutputStream();
                var out = new RegistryFriendlyByteBuf(new java.io.DataOutputStream(bytes), provider, connection);
                codec.encode(out, nested);
                optional.encode(out, java.util.Optional.empty());
                optional.encode(out, java.util.Optional.of(custom));
                codec.encode(out, plain);
                out.writeInt(0x12345678);
                for (boolean rewind : new boolean[]{true, false}) {
                    var input = new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()) {
                        @Override public boolean markSupported() { return rewind; }
                    });
                    var in = new RegistryFriendlyByteBuf(input, provider, connection);
                    var decoded = codec.decode(in);
                    if (decoded.isCustom() != connection.isNeoForge() || !decoded.test(new ItemStack(Item.stick))
                            || optional.decode(in).isPresent()
                            || optional.decode(in).orElseThrow().isCustom() != connection.isNeoForge()
                            || !codec.decode(in).test(new ItemStack(Item.stick))
                            || in.readInt() != 0x12345678 || input.available() != 0)
                        throw new AssertionError("Ingredient stream " + connection + " rewind=" + rewind);
                }
            } catch (java.io.IOException ex) { throw new AssertionError(ex); }
        }
    }

    public static void verifyMaterialCodec() {
        var marked = new ItemStack(Item.ingotCopper);
        marked.set(MAINTENANCE, true);
        var ingredient = throughWire(net.minecraft.world.item.crafting.Ingredient.CONTENTS_STREAM_CODEC,
                net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(false, marked));
        verifyIngredientWire(ingredient);
        if (!ingredient.test(marked) || ingredient.test(new ItemStack(Item.ingotCopper))
                || !ingredient.test(ingredient.display().items().getFirst()))
            throw new AssertionError("Item predicate sync");
        var resource = net.neoforged.neoforge.transfer.item.ItemResource.of(marked);
        if (!throughWire(net.neoforged.neoforge.transfer.item.ItemResource.STREAM_CODEC, resource).matches(marked))
            throw new AssertionError("Item resource sync");
        var water = net.minecraft.world.level.material.Fluids.WATER;
        if (water.state(1).getType() != Fluids.FLOWING_WATER || !water.isSame(Fluids.FLOWING_WATER)
                || Fluids.FLOWING_WATER.defaultFluidState().isSource()
                || Fluids.LAVA.state(8).getType() != Fluids.FLOWING_LAVA
                || Fluids.MILK.state(1).getType() != Fluids.FLOWING_MILK)
            throw new AssertionError("Flowing fluid states");
        var fluid = new net.neoforged.neoforge.fluids.FluidStack(water, 250);
        fluid.set(MAINTENANCE, true);
        var plain = new net.neoforged.neoforge.fluids.FluidStack(water, 250);
        var diff = net.neoforged.neoforge.fluids.crafting.DifferenceFluidIngredient.of(
                net.neoforged.neoforge.fluids.crafting.FluidIngredient.of(water),
                net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient.of(true, plain));
        var cost = throughWire(SizedFluidIngredient.STREAM_CODEC, new SizedFluidIngredient(diff, 250));
        if (cost.test(plain) || !cost.test(throughWire(net.neoforged.neoforge.fluids.FluidStack.STREAM_CODEC, fluid))
                || cost.test(fluid.copyWithAmount(249))) throw new AssertionError("Fluid predicate sync");
        verifyStackComponents(ITEM.getValueOrThrow(Identifier.parse("example:chip")));
        RegistryOps.json(DATA_COMPONENT_TYPE);
        var components = new PatchedDataComponentMap(DataComponentMap.builder().set(LEVEL, 1).build());
        components.set(LEVEL, 3);
        if (DATA_COMPONENT_TYPE.getValueOrThrow(Identifier.parse("example:level")) != LEVEL
                || LEVEL.getClass().getClassLoader() != Identifier.class.getClassLoader()
                || components.asPatch().get(LEVEL).orElseThrow() != 3) {
            throw new AssertionError("Component registration or patch failed");
        }
        if (Codec.class.getClassLoader() != Identifier.class.getClassLoader()) throw new AssertionError("Split DFU");
        var ops = RegistryOps.json(ITEM);
        var json = JsonParser.parseString("{\"input\":\"#c:ingots/copper\",\"count\":2}");
        var codec = MaterialRequirement.CODEC.codec();
        var malformed = json.deepCopy().getAsJsonObject();
        malformed.remove("count");
        if (!codec.parse(ops, malformed).isError()) throw new AssertionError("Missing count");
        malformed.addProperty("count", 65);
        if (!codec.parse(ops, malformed).isError()) throw new AssertionError("Out of range count");
        var rule = codec.parse(ops, json).getOrThrow();
        verifyComponentStorage(rule);
        var saved = codec.encodeStart(ops, rule).getOrThrow();
        if (!rule.input().contains(ITEM.wrapAsHolder(COPPER_INGOT))
                || !rule.input().contains(ITEM.wrapAsHolder(Item.ingotCopper))
                || rule.input().contains(ITEM.wrapAsHolder(Item.ingotIron))
                || !json.equals(saved) || !rule.equals(codec.parse(ops, saved).getOrThrow())) {
            throw new AssertionError("Material rule mismatch " + saved);
        }
    }

    static DeferredHolder<EntityType<?>,EntityType<DeferredShot>> shotType;
    static DeferredHolder<BlockEntityType<?>,BlockEntityType<ConflictingStorage>> storageType;
    static DeferredHolder<ParticleType<?>,SimpleParticleType> sparks;

    static final class DeferredShot extends EntitySnowball {
        @Override protected void onImpact(net.minecraft.RaycastCollision hit) {
            if (worldObj instanceof net.minecraft.WorldServer server)
                Particles.sendParticles(server, sparks.get(), posX, posY, posZ, 8, .12, .04);
            super.onImpact(hit);
        }
        DeferredShot(EntityType<DeferredShot> type, World world) { super(world); }
    }


    static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, "example");
    static final DeferredHolder<Attribute, Attribute> RESISTANCE =
            ATTRIBUTES.register("corrosion_resistance", id ->
                    new RangedAttribute(id.toString(), 0, 0, 16).setShouldWatch(true));
    static final TagKey<DamageType> CORROSIVE =
            TagKey.create(Registries.DAMAGE_TYPE, Identifier.parse("example:corrosive"));

    static final ResourceKey<DamageType> CORROSION =
            ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.parse("example:corrosion"));

    private static float afterResistance(float amount, double resistance) {
        return Math.max(0, amount - (float) resistance);
    }

    static void registerCombat(net.neoforged.bus.api.IEventBus modBus) {
        ATTRIBUTES.register(modBus);
        modBus.addListener(EntityAttributeModificationEvent.class,
                event -> event.add(EntityTypes.PLAYER, RESISTANCE));
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
            var target = event.getEntity();
            if (target.worldObj.isRemote || !event.getSource().is(target.worldObj, CORROSIVE)) return;
            var resistance = target.getAttribute(RESISTANCE);
            if (resistance != null) {
                event.setAmount(afterResistance(event.getAmount(), resistance.getAttributeValue()));
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class, event ->
                event.getDispatcher().register(Commands.literal("testcorrosion")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            var source = DamageSources.forWorld(player.worldObj).source(CORROSION);
                            double resistance = player.getAttributeValue(RESISTANCE);
                            float adjusted = source.is(player.worldObj, CORROSIVE) ? afterResistance(6, resistance) : 6;
                            var damage = new Damage(source, 6);
                            var result = player.attackEntityFrom(damage);
                            float lost = result == null ? 0 : result.getAmountOfHealthLost();
                            ctx.getSource().sendSuccess("Resistance " + resistance + ", after resistance " + adjusted
                                    + ", health lost " + lost, false);
                            return 1;
                        })));
    }

    static final class ExampleFluids {
        static final RecipeType<Etch> ETCHING = new RecipeType<>() {};
        static RecipeSerializer<Etch> serializer;
        record Input(FluidStack fluid) implements RecipeInput {
            public int size() { return 0; }
            public ItemStack getItem(int index) { throw new IndexOutOfBoundsException(index); }
            public boolean isEmpty() { return fluid.isEmpty(); }
        }
        record Etch(SizedFluidIngredient cost) implements Recipe<Input> {
            public RecipeType<Etch> getType() { return ETCHING; }
            public RecipeSerializer<Etch> getSerializer() { return serializer; }
            public boolean matches(Input input, net.minecraft.World world) { return cost.test(input.fluid); }
            public ItemStack assemble(Input input) { return new ItemStack(Item.copperNugget); }
        }
        static boolean process(FluidStacksResourceHandler tank,ItemStacksResourceHandler output) {
            var input=new Input(FluidUtil.getStack(tank,0));
            var match=net.minecraft.server.ReloadableServerResources.current().getRecipeManager()
                    .getRecipeFor(ETCHING,input,null);
            if (match.isEmpty()) return false;
            var recipe=match.get().value();
            try (var tx=Transaction.openRoot()) {
                if (!recipe.cost.extract(tank,0,tx) ||
                        output.insert(ItemResource.of(recipe.assemble(input)),1,tx)!=1) return false;
                tx.commit();
                return true;
            }
        }

        static final DeferredRegister<Fluid> fluids = DeferredRegister.create(Registries.FLUID,"example");
        static final DeferredRegister.Blocks blocks = DeferredRegister.createBlocks("example");
        static final DeferredRegister.Items items = DeferredRegister.createItems("example");
        static final DeferredHolder<Fluid, BaseFlowingFluid> acid = fluids.register("etchant", () ->
                new BaseFlowingFluid(Fluid.Properties.of().tickDelay(8).dropOff(2).slopeFindDistance(3),
                        ExampleFluids::block) {
                    @Override public void entityInside(net.minecraft.Entity entity,double depth) {
                        if (entity instanceof net.minecraft.EntityLivingBase living && entity.ticksExisted%20==0)
                            living.attackEntityFrom(new Damage(DamageSources.forWorld(entity.worldObj).source(CORROSION),6));
                    }
                });
        static final net.neoforged.neoforge.registries.DeferredBlock<LiquidBlock> liquid =
                blocks.register("etchant", () -> new LiquidBlock(acid.get()).textures("example:etchant_still","example:etchant_flow",0x95df31));
        static final class Basin extends Block implements net.minecraft.world.level.block.LiquidBlockContainer {
            static final net.minecraft.world.level.block.state.properties.BooleanProperty FILLED =
                    net.minecraft.world.level.block.state.properties.BooleanProperty.create("filled");
            Basin() {
                super(BlockBehaviour.Properties.of().material(Material.stone).strength(2)
                        .extendedStateProperties(FILLED).texture(Identifier.parse("example:copper_ore")));
            }
            @Override public FluidState getFluidState(BlockState state) {
                return state.getValue(FILLED) ? acid.get().getSource() : Fluids.EMPTY.defaultFluidState();
            }
            public BlockState afterPickup(BlockState state) {
                return state.getValue(FILLED) ? state.setValue(FILLED,false) : null;
            }
            public BlockState withLiquid(BlockState state,FluidState source) {
                return !state.getValue(FILLED) && source.isSource() && source.is(acid.get())
                        ? state.setValue(FILLED,true) : null;
            }
        }
        static final net.neoforged.neoforge.registries.DeferredBlock<Basin> basin =
                blocks.register("etching_basin",Basin::new);
        static LiquidBlock block() { return liquid.get(); }
        static final net.neoforged.neoforge.registries.DeferredItem<FluidBucketItem> bucket =
                items.registerItem("iron_etchant_bucket", p -> new FluidBucketItem(acid,p));
        static final net.neoforged.neoforge.registries.DeferredItem<SharedBucketItem> copper =
                items.registerItem("copper_fluid_bucket", p -> new SharedBucketItem(() -> Item.bucketCopperEmpty,
                        p.texture(Identifier.parse("example:bucket_surface"))));
        static void register(net.neoforged.bus.api.IEventBus bus) {
            var kinds=DeferredRegister.create(Registries.RECIPE_TYPE,"example");
            kinds.register("etching", () -> ETCHING);
            kinds.register(bus);
            var serializers=DeferredRegister.create(Registries.RECIPE_SERIALIZER,"example");
            serializers.register("etching", () -> serializer=new RecipeSerializer<>(
                    SizedFluidIngredient.CODEC.fieldOf("cost").xmap(Etch::new,Etch::cost)));
            serializers.register(bus);
            items.registerSimpleBlockItem(basin);
            fluids.register(bus);
            blocks.register(bus);
            items.register(bus);
            bus.addListener(RegisterFluidBucketsEvent.class, e ->
                    e.register(Item.bucketIronEmpty,acid.get(),bucket.get()));
            bus.addListener(FMLCommonSetupEvent.class, e -> {
                FluidInteractionRegistry.addInteraction(acid.get(), c -> c.other().getType().isSame(Fluids.LAVA),
                        BlockState.of(net.minecraft.Block.cobblestone,0));
                var dry=BlockState.of(basin.get(),0);
                var full=basin.get().withLiquid(dry,acid.get().getSource());
                if (!full.getFluidState().is(acid.get()) || !dry.equals(basin.get().afterPickup(full)))
                    throw new AssertionError("Contained source");
                for (int i=0;i<16;i++) {
                    var state = BlockState.of(block(),i);
                    if (!state.getFluidState().createLegacyBlock().equals(state)) throw new AssertionError("Fluid level "+i);
                }
            });
        }
    }

    private static final TicketController MACHINE = new TicketController(Identifier.parse("example:machine"));

    // Invoke on start and on shutdown/removal, never on ordinary chunk unload.
    static boolean machineEnabled(net.minecraft.WorldServer level, net.minecraft.core.BlockPos pos, boolean enabled) {
        return MACHINE.forceChunk(level, pos, pos.getX() >> 4, pos.getZ() >> 4, enabled, false);
    }

    static boolean mineBelow(net.minecraft.WorldServer level, net.minecraft.core.BlockPos pos, ItemStack tool,
                             java.util.function.Consumer<ItemStack> output) {
        var id = java.util.UUID.nameUUIDFromBytes(("example:machine/" + pos.asLong()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return FakePlayerFactory.get(level, id, "[Excavator]").operate(pos, tool, player -> player.harvest(pos.below()), output);
    }

    static void deferred(net.neoforged.bus.api.IEventBus bus) {
        var early = new java.util.concurrent.atomic.AtomicReference<ItemStack>();
        bus.addListener(net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.class, event -> {
            var silver = new ItemStack(Item.ingotSilver);
            silver.set(MAINTENANCE, true);
            early.set(silver);
            event.modifyMatching((item, defaults) -> item == Item.ingotSilver && defaults.has(LEVEL),
                    (builder, lookup, item) -> builder.set(LEVEL, builder.get(LEVEL) + 1));
            event.modify(Item.ingotSilver, (builder, lookup, item) -> builder.set(LEVEL, 1));
        });
        bus.addListener(RegisterTooltipAppendersEvent.class, event -> {
            event.registerComponentAppenderAfterAll(LEVEL, (stack, context, out) ->
                    out.accept("Level " + stack.get(LEVEL)));
            event.registerComponentAppenderBefore(MAINTENANCE, LEVEL, (stack, context, out) -> {
                if (stack.get(MAINTENANCE)) out.accept("Maintenance");
            });
        });
        bus.addListener(FMLClientSetupEvent.class, event -> {
            var silver = new ItemStack(Item.ingotSilver);
            silver.set(MAINTENANCE, true);
            var lines = new java.util.ArrayList<String>();
            var context = new TooltipContext(null, true, null);
            RegisterTooltipAppendersEvent.append(TooltipLocation.POST_CUSTOM, silver, context, lines);
            if (!lines.equals(java.util.List.of("Maintenance", "Level 2"))) throw new AssertionError(lines);
            lines.clear();
            context.hide(LEVEL);
            RegisterTooltipAppendersEvent.append(TooltipLocation.POST_CUSTOM, silver, context, lines);
            if (!lines.equals(java.util.List.of("Maintenance")) || silver.get(LEVEL) != 2)
                throw new AssertionError("Tooltip visibility " + lines);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, event -> {
            if (event.isAdvanced() && event.getItemStack().getItem() == Item.ingotSilver)
                event.getToolTip().replaceAll(line -> "Level 2".equals(line) ? "Silver level 2" : line);
        });
        bus.addListener(FMLCommonSetupEvent.class, event -> {
            var silver = early.getAndSet(null);
            if (silver.get(LEVEL) != 2 || !silver.get(MAINTENANCE)) throw new AssertionError("Default rebase");
            silver.remove(LEVEL);
            var saved = silver.writeToNBT(new NBTTagCompound());
            if (ItemStack.loadItemStackFromNBT(saved).has(LEVEL) || new ItemStack(Item.ingotSilver).get(LEVEL) != 2)
                throw new AssertionError("Default removal");
            var copperSound = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT
                    .getValueOrThrow(Identifier.parse("example:copper"));
            if (!copperSound.location().equals(Identifier.parse("example:copper")))
                throw new AssertionError("SoundEvent mismatch");
            var pingStat = net.minecraft.stats.CustomStats.get(Identifier.parse("example:copper_pings"));
            if (!"minecraft:custom|example:copper_pings".equals(
                    org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization.clientKey(pingStat)))
                throw new AssertionError("CustomStat serialization key mismatch");
            net.minecraft.IBehaviorDispenseItem behavior = (source, stack) -> stack;
            net.minecraft.world.level.block.DispenserBlock.registerBehavior(COPPER_INGOT, behavior);
            if (net.minecraft.world.level.block.DispenserBlock.getBehavior(COPPER_INGOT) != behavior)
                throw new AssertionError("DispenserBehavior registration mismatch");
        });
        bus.addListener(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent.class, event ->
                event.register(new net.minecraft.KeyBinding("key.example.ping", 44)));
        bus.addListener(RegisterTicketControllersEvent.class, e -> e.register(MACHINE));
        var effects = DeferredRegister.create(Registries.ENCHANTMENT_EFFECT_COMPONENT_TYPE, "example");
        effects.register("sample", () -> SAMPLE);
        effects.register(bus);
        registerCombat(bus);
        ExampleFluids.register(bus);
        var sounds = DeferredRegister.create(Registries.SOUND_EVENT, "example");
        sounds.register("copper", () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.parse("example:copper")));
        sounds.register(bus);
        var customStats = DeferredRegister.create(Registries.CUSTOM_STAT, "example");
        customStats.register("copper_pings", () -> Identifier.parse("example:copper_pings"));
        customStats.register(bus);
        var items = DeferredRegister.createItems("example");
        var blocks = DeferredRegister.createBlocks("example");
        var materials = DeferredRegister.createMaterials("example");
        var titanium = materials.registerMaterial("titanium", m -> m.setDurability(100000)
                .setMetal(true).setMinHarvestLevel(5).setDamageVsEntity(7.0f).setHarvestEfficiency(3.5f).setArmorProtection(11));
        var curses = DeferredRegister.createCurses("example");
        var heavySteps = curses.registerSimpleCurse("heavy_steps");
        var bossMark = curses.registerCurse("boss_mark", slot -> new net.minecraft.Curse(slot, "example.boss_mark").setRandomlySelectable(false));
        items.registerItem("river_bow", net.minecraft.ItemBow::new, p -> p.layeredBow().material(net.minecraft.Material.wood).durability(192));
        items.registerItem("river_arrow", net.minecraft.ItemArrow::new, p -> p.material(net.minecraft.Material.iron));
        items.registerItem("reed_bow", p -> new Item(p.layeredBow().stacksTo(1)) {
            @Override public boolean canPerformAction(ItemInstance stack, ItemAbility action) {
                return action == net.minecraft.world.item.MiteItemAbilities.BOW_SHOOT || super.canPerformAction(stack, action);
            }
        });
        var reed = items.registerItem("reed_arrow", p -> new Item(p) {
            @Override public ItemStack getDefaultInstance() {
                var stack = super.getDefaultInstance();
                stack.set(MAINTENANCE, true);
                return stack;
            }
            @Override public boolean canPerformAction(ItemInstance stack, ItemAbility action) {
                return action == net.minecraft.world.item.MiteItemAbilities.ARROW_AMMO || super.canPerformAction(stack, action);
            }
            @Override public net.minecraft.ItemArrow getArrowProjectile(ItemStack stack) {
                return Item.arrowIron;
            }
        });
        if (System.getProperty("probe.packRoot") != null) {
            var tiers = DeferredRegister.create(Registries.WORKBENCH_TIER, "example");
            tiers.register("titanium", () -> new WorkbenchTier(titanium.get(), .8f));
            tiers.register(bus);
            var pair = new FurnaceBlock.Pair(Identifier.parse("example:kiln"), Identifier.parse("example:lit_kiln"), 5);
            items.registerSimpleBlockItem(blocks.register("kiln", pair::idleBlock));
            blocks.register("lit_kiln", pair::litBlock);
            items.registerSimpleBlockItem(blocks.register("bench", () -> new WorkbenchBlock(Identifier.parse("example:titanium"))));
            items.registerSimpleItem("titanium", p -> p.craftingDifficulty(10));
            items.registerSimpleItem("hammer", p -> p.craftingDifficulty(10));
        }
        var components = DeferredRegister.createDataComponents("example");
        var entities = DeferredRegister.createEntities("example");
        var tiles = DeferredRegister.createBlockEntities("example");
        var potions = DeferredRegister.create(Registries.MOB_EFFECT, "example");
        var enchants = DeferredRegister.createNativeEnchantments("example");
        var level = components.<Integer>registerComponentType("deferred_level", b -> b.persistent(Codec.INT));
        var firstBuild = new java.util.concurrent.atomic.AtomicBoolean(true);
        var chip = items.registerSimpleItem("new_chip", p -> p.stacksTo(16).component(level.get(), 1)
                .craftRemainder(new ItemStackTemplate(reed.get(), 2, DataComponentPatch.builder().set(MAINTENANCE, true).build()))
                .delayedComponent(level.get(), lookup -> {
                    if (firstBuild.getAndSet(false) && lookup.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("example:new_chip"))).areComponentsBound())
                        throw new AssertionError("Default components bound before initialization");
                    return 4;
                }));
        var ore = blocks.register("new_ore", CopperOre::new);
        var form = items.registerItem("new_ore", props -> new SaltItem(ore.get(), props.useBlockDescriptionPrefix()));
        var source = blocks.registerSimpleBlock("separate_source");
        var separate = items.registerSimpleBlockItem("separate_form", source, props -> props.stacksTo(7)
                .delayedComponent(level.get(), lookup -> {
                    var itemsView = lookup.lookupOrThrow(Registries.ITEM);
                    var tag = net.minecraft.tags.TagKey.create(Registries.ITEM, Identifier.parse("probe:component_overlay"));
                    return itemsView.get(tag).isPresent() ? 2 : 1;
                }));
        bus.addListener(net.neoforged.neoforge.event.ModifyDefaultComponentsEvent.class, event -> {
            event.modifyMatching((item, values) -> item == separate.get() && values.get(level.get()) == 12,
                    (builder, lookup, item) -> builder.set(level.get(), 13));
            event.modify(separate, (builder, lookup, item) -> builder.set(level, builder.get(level.get()) + 10));
        });
        var rock = blocks.registerSimpleBlock("new_rock", p -> p.strength(2));
        var rockItem = items.registerSimpleBlockItem(rock);
        var titaniumStrongbox = blocks.register("titanium_strongbox",
                () -> new StrongboxBlock(titanium.get()).setContainerTitleKey("container.example.titanium_strongbox"));
        items.registerSimpleBlockItem(titaniumStrongbox);
        var explicitStrongbox = blocks.register("explicit_strongbox",
                () -> new ExplicitStrongbox(titanium.get()));
        items.registerSimpleBlockItem(explicitStrongbox);
        var savedAddBlocks = new java.util.concurrent.atomic.AtomicReference<BlockEntityTypeAddBlocksEvent>();
        bus.addListener(BlockEntityTypeAddBlocksEvent.class, event -> {
            savedAddBlocks.set(event);
            var strongboxType = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE
                    .getValueOrThrow(Identifier.parse("mite:strongbox"));
            event.modify(strongboxType, explicitStrongbox.get());
            // Idempotent repeat for the same type.
            event.modify(strongboxType, explicitStrongbox.get());
            if (!event.hasBlock(strongboxType, explicitStrongbox.get())
                    || !event.getAllTypes().contains(strongboxType)) {
                throw new AssertionError("BlockEntityTypeAddBlocksEvent did not register explicit strongbox");
            }
            try {
                event.modify(strongboxType, ore.get());
                throw new AssertionError("Allowed conflicting BlockEntityType binding");
            } catch (IllegalArgumentException expected) {}
        });
        try {
            items.registerSimpleBlockItem(rock);
            throw new AssertionError("Repeated item form");
        } catch (IllegalArgumentException expected) {}
        var shot = entities.registerEntityType("new_shot", DeferredShot.class, DeferredShot::new, MobCategory.MISC);
        var tile = tiles.registerBlockEntityType("new_storage", ConflictingStorage.class, ConflictingStorage::new, ore);
        shotType = shot;
        storageType = tile;
        var particles = DeferredRegister.create(net.minecraft.core.registries.Registries.PARTICLE_TYPE, "example");
        sparks = particles.register("copper_spark", SimpleParticleType::new);
        particles.register(bus);
        var glmSerializers = DeferredRegister.create(
                net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, "example");
        glmSerializers.register("append_item", () -> AppendItemLootModifier.CODEC);
        glmSerializers.register(bus);
        var biomeSerializers = DeferredRegister.create(
                net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, "example");
        biomeSerializers.register("cool_biome", () -> CoolBiome.CODEC);
        biomeSerializers.register(bus);
        var structureSerializers = DeferredRegister.create(
                net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.STRUCTURE_MODIFIER_SERIALIZERS, "example");
        structureSerializers.register("whole_structure", () -> WholeStructure.CODEC);
        structureSerializers.register(bus);
        var potion = potions.register("new_potion", SamplePotion::new);
        var treasure = enchants.registerNativeEnchantment("treasure", Treasure::new);
        var salt = items.registerSimpleItem("salt_crystal", p -> p.texture(Identifier.parse("example:shared")));
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "example");
        var machines = tabs.register("machines", () -> CreativeModeTab.builder()
                .title("itemGroup.example.machines").icon(chip::toStack)
                .withTabsBefore(CreativeModeTabs.TOOLS_AND_UTILITIES).withTabsAfter(CreativeModeTabs.COMBAT)
                .displayItems((parameters, output) -> {
                    output.accept(chip.get());
                    output.accept(ore.get());
                    output.accept(salt.get(), CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
                }).build());
        tabs.register("hidden", () -> CreativeModeTab.builder()
                .title("itemGroup.example.hidden").icon(rockItem::toStack)
                .displayItems((parameters, output) ->
                        output.accept(rockItem.get(), CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY)).build());
        tabs.register(bus);
        bus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) event.accept(chip.get());
            if (!event.getTabKey().equals(machines.key())) return;
            event.insertBefore(chip.toStack(), new ItemStack(Item.stick));
            event.insertAfter(chip.toStack(), new ItemStack(Item.redstone));
            event.replace(new ItemStack(Item.stick), new ItemStack(Item.diamond));
            event.remove(new ItemStack(Item.redstone));
            event.accept(chip.get());
            var tagged = chip.toStack();
            var tag = new NBTTagCompound();
            tag.setInteger("sample", 1);
            tagged.setTagCompound(tag);
            event.accept(tagged);
            tag.setInteger("sample", 2);
            event.accept(tagged);
        });
        items.registerItem("river_rod", RiverRod::new);
        var tonic = items.registerItem("rod_tonic", RodTonic::new);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemFishedEvent.class, event -> {
            var rod = event.getRod();
            if (rod != null && rod.getEnchantmentLevel(treasure.getDelegate()) > 0)
                event.getDrops().add(new ItemStack(salt.get()));
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.AnvilUpdateEvent.class, event -> {
            var left = event.getLeft();
            if (left == null || event.getRight() == null || event.getRight().getItem() != tonic.get()
                    || !left.canPerformAction(ItemAbilities.FISHING_ROD_CAST) || left.getItemDamage() <= 0) return;
            var repaired = left.copy();
            repaired.setItemDamage(0);
            event.setOutput(repaired);
            event.setMaterialCost(1);
            event.setRemainder(new ItemStack(Item.glassBottle));
        });
        var enchant = enchants.registerNativeEnchantment("new_enchant", SampleEnchantment::new);
        materials.register(bus);
        curses.register(bus);
        items.register(bus);
        blocks.register(bus);
        bus.addListener(net.neoforged.neoforge.registries.RegisterEvent.class, event -> {
            if (event.getRegistryKey().equals(Registries.BLOCK)) {
                if (!source.isBound() || separate.isBound() || Item.BY_BLOCK.containsKey(source.get())
                        || ITEM.containsKey(form.getId()) || ITEM.containsKey(rockItem.getId()))
                    throw new AssertionError("Item form published during block registration");
            }
            if (event.getRegistryKey().equals(Registries.ITEM)) {
                if (separate.getDelegate() != ITEM.getOrThrow(separate.key())
                        || source.getDelegate() != BLOCK.getOrThrow(source.key())
                        || Item.BY_BLOCK.get(source.get()) != separate.get() || separate.get().getBlock() != source.get()
                        || source.asItem() != separate.get() || new ItemStack(source.get()).getItem() != separate.get()
                        || !separate.get().getDescriptionId().equals("block.example.separate_form")
                        || separate.get().getItemStackLimit(0, 0) != 7)
                    throw new AssertionError("Independent block item registration");
            }
        });
        entities.register(bus);
        tiles.register(bus);
        potions.register(bus);
        enchants.register(bus);
        components.register(bus);
        bus.addListener(FMLCommonSetupEvent.class, event -> {
            var stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:tool")));
            var copy = stack.copy();
            stack.set(MAINTENANCE, true);
            stack.addEnchantment(enchant.get(), 2);
            if (stack.getEnchantmentTagList() != null || stack.getEnchantmentLevel(enchant.getDelegate()) != 1
                    || stack.getAllEnchantments(NATIVE_ENCHANTMENT).getLevel(enchant.getDelegate()) != 1 || copy.getEnchantmentLevel(enchant.getDelegate()) != 0
                    || stack.isCombineRepairable() || !copy.isCombineRepairable() || stack.getRepairCost() != 3)
                throw new AssertionError("Dynamic enchantments or repair rules");
            if (stack.getEquipmentModifiers().modifiers().getFirst().create().isSaved()
                    || !copy.getEquipmentModifiers().modifiers().isEmpty()
                    || !net.minecraft.DamageSource.water.is(DamageTypes.WATER)
                    || !net.minecraft.DamageSource.drown.is(DamageTypes.DROWN))
                throw new AssertionError("Equipment or damage source mapping");
            var template = new ItemStackTemplate(chip.get(), 2, DataComponentPatch.builder()
                    .set(level.get(), 6).build());
            var created = template.create();
            net.minecraft.world.item.ItemInstance instance = created;
            var applied = template.apply(3, DataComponentPatch.builder().set(level.get(), 9)
                    .set(DataComponents.REPAIR_COST, 5).build());
            if (!Item.CODEC_WITH_BOUND_COMPONENTS.encodeStart(JsonOps.INSTANCE, chip.getDelegate()).isSuccess()
                    || template.getMaxStackSize() != 16 || template.get(level.get()) != 6
                    || instance.count() != 2 || instance.get(level.get()) != 6
                    || !ItemStackTemplate.fromNonEmptyStack(created).equals(template)
                    || applied.getCount() != 3 || applied.get(level.get()) != 6
                    || applied.get(DataComponents.REPAIR_COST) != 5
                    || template.withCount(17).create() != ItemStack.EMPTY)
                throw new AssertionError("Bound template materialization");
            var remainder = template.getCraftingRemainder();
            var crafted = net.minecraft.world.item.crafting.CraftingPlan.remainder(created, null);
            if (crafted == null || crafted.getCount() != 2 || !crafted.get(MAINTENANCE)
                    || remainder == null || remainder != instance.getCraftingRemainder() || remainder.count() != 2
                    || !remainder.canPerformAction(net.minecraft.world.item.MiteItemAbilities.ARROW_AMMO) || !remainder.get(MAINTENANCE)
                    || remainder.create().getItem() != reed.get())
                throw new AssertionError("Template remainder or item ability");
            var target = net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT.wrapAsHolder(enchant.get());
            var enchanted = new ItemStackTemplate(stack.getItem(), DataComponentPatch.builder()
                    .set(MAINTENANCE, true).set(DataComponents.ENCHANTMENTS,
                            ItemEnchantments.EMPTY.with(target.unwrapKey().orElseThrow().identifier(), 2)).build());
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent.class, query -> {
                if (query.getStack() == enchanted && query.isTargetting(target))
                    query.getEnchantments().upgrade(target, 4);
            });
            if (enchanted.getTagEnchantments().getLevel(target) != 2 || enchanted.getEnchantmentLevel(target) != 4
                    || enchanted.create().getEnchantmentLevel(target) != 3)
                throw new AssertionError("Template enchantment query");
            var custom = reed.toStack(3);
            if (!custom.has(MAINTENANCE) || custom.getCount() != 3 || custom == reed.toStack()
                    || custom.typeHolder() != reed.get().builtInRegistryHolder())
                throw new AssertionError("Deferred default stack");
            var empty = chip.toStack(0);
            if (!empty.isEmpty() || empty.getCount() != 0 || empty.getItem() != net.minecraft.Items.AIR
                    || empty.typeHolder() != net.minecraft.Items.AIR.builtInRegistryHolder() || !ItemStack.EMPTY.isEmpty())
                throw new AssertionError("Empty stack semantics");
            empty.setCount(2);
            if (empty.getItem() != chip.get() || empty.getCount() != 2 || empty.get(level.get()) != 4)
                throw new AssertionError("Lost holder on count change");
            var noForm = net.neoforged.neoforge.registries.DeferredBlock.createBlock(Identifier.parse("example:shared"));
            if (noForm.asItem() != net.minecraft.Items.AIR) throw new AssertionError("Same-name item became a block form");
            try {
                noForm.toStack();
                throw new AssertionError("Created stack for a block without an item");
            } catch (IllegalStateException expected) {
                if (!expected.getMessage().contains("corresponding item")) throw expected;
            }
            if (chip.toStack(2).get(level.get()) != 4 || chip.toStack(2).stackSize != 2
                    || ore.toStack().getItem() != form.get() || form.get().getBlock() != ore.get()
                    || rock.asItem() != rockItem.get() || rockItem.get().getBlock() != rock.get()
                    || Highway.getEntityType(DeferredShot.class).orElseThrow() != shot.get()
                    || Highway.getBlockEntityType(ore.get()).orElseThrow() != tile.get()
                    || net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getId(potion.get()) < 24
                    || Enchantment.enchantmentsList[enchant.get().effectId] != enchant.get()
                    || net.minecraft.core.registries.BuiltInRegistries.MATERIAL.getValueOrThrow(Identifier.parse("example:titanium")) != titanium.get()
                    || titanium.get().getDamageVsEntity() != 7.0f
                    || titanium.get().getCustomHarvestEfficiency() != 3.5f
                    || titanium.get().getCustomArmorProtection() != 11
                    || net.minecraft.Curse.cursesList[heavySteps.get().id] != heavySteps.get()
                    || net.minecraft.Curse.cursesList[bossMark.get().id] != bossMark.get()
                    || !heavySteps.get().isRandomlySelectable() || bossMark.get().isRandomlySelectable())
                throw new AssertionError("Deferred registry adapters");
            var closedAddBlocks = savedAddBlocks.get();
            if (closedAddBlocks == null) throw new AssertionError("BlockEntityTypeAddBlocksEvent did not fire");
            try {
                closedAddBlocks.modify(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE
                        .getValueOrThrow(Identifier.parse("mite:strongbox")), rock.get());
                throw new AssertionError("Modified BlockEntityType after event closed");
            } catch (IllegalStateException expected) {}
            var rng = new java.util.Random(0);
            for (int i = 0; i < 200; i++) {
                if (net.minecraft.Curse.getRandomCurse(rng) == bossMark.get())
                    throw new AssertionError("Selected non-random curse");
            }
        });
    }

    private static final class ExplicitStrongbox extends StrongboxBlock {
        ExplicitStrongbox(Material material) {
            super(material);
        }
    }

    private static final class SamplePotion extends net.minecraft.world.effect.MobEffect {
        private SamplePotion() { super(net.minecraft.world.effect.MobEffectCategory.BENEFICIAL, 0x123456); }
    }

    private static final class RiverRod extends Item implements net.minecraft.IDamageableItem {
        RiverRod(Item.Properties properties) { super(properties.durability(192).texture(Identifier.parse("example:shared"))); }
        @Override public int getNumComponentsForDurability() { return 1; }
        @Override public int getRepairCost() { return 1; }
        @Override public int getItemEnchantability() { return Item.fishingRodIron.getItemEnchantability(); }
        @Override public boolean canPerformAction(ItemInstance stack,ItemAbility action) {
            return action == ItemAbilities.FISHING_ROD_CAST || super.canPerformAction(stack,action);
        }
        @Override public boolean onItemRightClick(net.minecraft.EntityPlayer player,float partial,boolean ctrl) {
            return useFishingRod(player,partial,ctrl);
        }
    }

    private static final class RodTonic extends Item {
        RodTonic(Item.Properties properties) { super(properties.stacksTo(1).texture(Identifier.parse("example:shared"))); }
        @Override public boolean isAnvilIngredient(ItemStack stack) { return true; }
    }

    private static final class Treasure extends Enchantment {
        Treasure(int id) { super(id, EnumRarity.common, 1); }
        @Override public String getNameSuffix() { return "treasure"; }
        @Override public boolean canEnchantItem(Item item) { return item instanceof net.minecraft.ItemFishingRod || item instanceof RiverRod; }
        @Override public boolean isOnCreativeTab(CreativeTabs tab) { return false; }
    }

    private static final class SampleEnchantment extends Enchantment {
        private SampleEnchantment(int ignoredId) { super(ignoredId, EnumRarity.common, 1); }
        @Override public String getNameSuffix() { return "sample"; }
        @Override public boolean canEnchantItem(Item item) { return true; }
        @Override public boolean isOnCreativeTab(CreativeTabs tab) { return false; }
    }

    private static final class LegacyNumericBlock extends Block {
        private LegacyNumericBlock(int ignoredId) { super(ignoredId, Material.stone, new net.minecraft.BlockConstants()); }
    }

    private static final class LegacyNumericItem extends Item {
        private LegacyNumericItem(int ignoredId) { super(ignoredId, Material.stone, "legacy_numeric"); }
    }

    private static final class Projectile extends EntitySnowball {
        private Projectile(EntityType<Projectile> type, World world) {
            super(world);
            if (getType() != type) throw new AssertionError("Type unavailable in constructor");
        }
    }

    private static final class Storage extends TileEntity {
        private Storage(int x) { xCoord = x; }

        @Override public net.neoforged.neoforge.model.data.ModelData getModelData() {
            return net.neoforged.neoforge.model.data.ModelData.of(CopperOre.ACTIVE, getPersistentData().getBoolean("active"));
        }
    }

    static final class ConflictingStorage extends TileEntity {}

    private static void checkEntityTypes() {
        var name = Identifier.parse("example:shared_type");
        var projectile = Highway.registerEntityType(name, Projectile.class,
                EntityType.Builder.of(Projectile::new, MobCategory.MISC).sized(0.75F, 1.25F));
        var sample = projectile.create(null);
        if (sample.width != 0.75F || sample.height != 1.25F
                || sample.boundingBox.minX != sample.posX - 0.375
                || sample.boundingBox.maxY - sample.boundingBox.minY != 1.25
                || !"entity.example.shared_type".equals(projectile.getDescriptionId())) {
            throw new AssertionError("Entity dimensions or name");
        }
        int id = ENTITY_TYPE.getId(projectile);
        if (id <= 540 || id > Short.MAX_VALUE || EntityList.getClassFromID(id) != Projectile.class
                || EntityList.getEntityID(projectile.create(null)) != id
                || EntityList.createEntityByID(id, null).getType() != projectile
                || EntityList.createEntityByName(name.toString(), null).getType() != projectile
                || EntityList.getEntityInstanceByNameCaseInsensitive("Example:Shared_Type", null).getType() != projectile) {
            throw new AssertionError("Incorrect projectile mapping");
        }
        var duplicate = Identifier.parse("example:duplicate");
        try {
            Highway.registerEntityType(duplicate, Projectile.class, EntityType.Builder.of(Projectile::new, MobCategory.MISC));
            throw new AssertionError("Duplicate class accepted");
        } catch (IllegalArgumentException expected) {
            if (ENTITY_TYPE.containsKey(duplicate) || EntityList.getClassFromID(id) != Projectile.class) {
                throw new AssertionError("Partial entity registration");
            }
        }
        var tile = Highway.registerBlockEntityType(Highway.blockEntityTypeKey(name), Storage.class,
                BlockEntityType.Builder.of(() -> new Storage(17), COPPER_ORE));
        var tag = new NBTTagCompound();
        var placed = COPPER_ORE.createNewTileEntity(null);
        if (!COPPER_ORE.hasTileEntity() || placed.getType() != tile
                || !"block.example.shared_type".equals(placed.getUnlocalizedInvName())
                || Highway.getBlockEntityType(COPPER_ORE).orElseThrow() != tile) {
            throw new AssertionError("Block entity provider");
        }
        try {
            Highway.registerBlockEntityType(duplicate, ConflictingStorage.class,
                    BlockEntityType.Builder.of(ConflictingStorage::new, COPPER_ORE));
            throw new AssertionError("Duplicate block binding");
        } catch (IllegalArgumentException expected) {
            if (Highway.getBlockEntityType(ConflictingStorage.class).isPresent()
                    || net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(duplicate)) {
                throw new AssertionError("Partial block entity registration");
            }
        }
        placed.writeToNBT(tag);
        var loaded = TileEntity.createAndLoadEntity(tag);
        if (loaded.getType() != tile || loaded.xCoord != 17 || !name.toString().equals(tag.getString("id"))) {
            throw new AssertionError("Incorrect block entity mapping");
        }
    }

    @Override
    public void onInitialize() {
        if (net.neoforged.neoforge.data.loading.DatagenModLoader.isRunningDataGen() != Boolean.getBoolean("probe.datagen"))
            throw new AssertionError("Incorrect datagen flag during mod initialization");
        EventProbe.verify();
        // This fixture intentionally uses a resource domain different from its mod ID.
        if (!net.xiaoyu233.fml.FishLoader.isServer())
            net.xiaoyu233.fml.ModResourceManager.addResourcePackDomain("example");
        Highway.preserveOnItem(COPPER_ORE, CopperOre.LIT);
        COPPER_INGOT.setCraftingDifficultyAsComponent(10.0F);
        org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.enable("highway_example");
        var numericBlock = new LegacyNumericBlock(3000);
        var numericItem = new LegacyNumericItem(3000);
        if (numericBlock.blockID == 3000 || numericItem.itemID == 3256) {
            throw new AssertionError("Legacy constructor numeric IDs were not ignored");
        }
        var reference = numericBlock.builtInRegistryHolder();
        var itemReference = numericItem.builtInRegistryHolder();
        if (reference.isBound() || reference.value() != numericBlock
                || itemReference.isBound() || itemReference.value() != numericItem)
            throw new AssertionError("Expected an intrusive holder before registration");
        var numericKey = Identifier.parse("example:legacy_numeric");
        net.minecraft.core.Registry.register(BLOCK, numericKey, numericBlock);
        net.minecraft.core.Registry.register(ITEM, numericKey, numericItem);
        if (!reference.isBound() || reference != BLOCK.get(numericKey).orElseThrow()
                || !itemReference.isBound() || itemReference != ITEM.get(numericKey).orElseThrow())
            throw new AssertionError("Registration replaced the block holder");
        var samplePotion = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT, Identifier.parse("example:sample"), new SamplePotion());
        int requestedEnchantmentId = 1;
        var sampleEnchantment = Highway.registerNativeEnchantment(Identifier.parse("example:sample"), ignored -> new SampleEnchantment(requestedEnchantmentId));
        int requestedCurseId = 1;
        var sampleCurse = Highway.registerCurse(Identifier.parse("example:sample"), ignored -> new net.minecraft.Curse(requestedCurseId, "example.sample"));
        if (sampleEnchantment.effectId == requestedEnchantmentId
                || sampleCurse.id == requestedCurseId
                || net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getResourceKeyOrThrow(samplePotion).identifier()
                .equals(Identifier.parse("example:sample")) == false
                || net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT.getResourceKeyOrThrow(sampleEnchantment).identifier()
                .equals(Identifier.parse("example:sample")) == false
                || net.minecraft.core.registries.BuiltInRegistries.CURSE.getResourceKeyOrThrow(sampleCurse).identifier()
                .equals(Identifier.parse("example:sample")) == false) {
            throw new AssertionError("Numeric legacy effect constructor arguments were not ignored");
        }
        checkEntityTypes();
        if (BLOCK.getValue(ORE) != COPPER_ORE || !COPPER_ORE.initialized
                || !(ITEM.getValue(ORE) instanceof ItemBlock form) || form.getBlock() != COPPER_ORE
                || ITEM.getValue(INGOT) != COPPER_INGOT || new ItemStack(COPPER_ORE).getItem() != form
                || new ItemStack(COPPER_INGOT).getItem() != COPPER_INGOT) {
            throw new AssertionError("Wrong immediate bindings");
        }
        if (!"block.example.copper_ore".equals(COPPER_ORE.getDescriptionId())
                || !COPPER_ORE.getDescriptionId().equals(form.getDescriptionId())
                || !"example:copper_ore".equals(COPPER_ORE.getTextureName())
                || !"item.example.copper_ingot".equals(COPPER_INGOT.getDescriptionId())
                || !"copper_ingot".equals(COPPER_INGOT.getIconString())) {
            throw new AssertionError("Wrong Highway defaults");
        }
        var nested = Highway.registerItem(Identifier.parse("example:metals/test"), DefaultItem::new);
        if (!"item.example.metals.test".equals(nested.getDescriptionId())
                || !"example:metals/test".equals(nested.getIconString())) {
            throw new AssertionError("Nested item defaults");
        }
        var key = Highway.itemKey(Identifier.parse("example:chip"));
        Item chip = Highway.registerItem(key, () -> new Item(new Item.Properties()
                .setId(key).component(LEVEL, 1).material(Material.stone).stacksTo(32).craftingDifficulty(10)));
        if (chip.getItemStackLimit(0, 0) != 32 || !chip.hasMaterial(Material.stone)
                || !"item.example.chip".equals(chip.getDescriptionId())) throw new AssertionError("Properties");
        var tool = Highway.registerItem(Identifier.parse("example:tool"), Tool::new);
        var first = new ItemStack(tool);
        var second = first.copy();
        first.set(MAINTENANCE, true);
        if (!ItemAbilities.DEFAULT_AXE_ACTIONS.contains(ItemAbilities.AXE_STRIP)
                || !ItemAbilities.DEFAULT_HOE_ACTIONS.contains(ItemAbilities.HOE_TILL)
                || !ItemAbilities.DEFAULT_SHOVEL_ACTIONS.contains(ItemAbilities.SHOVEL_FLATTEN)
                || !ItemAbilities.DEFAULT_SHIELD_ACTIONS.contains(ItemAbilities.SHIELD_BLOCK))
            throw new AssertionError("Default item actions");
        if (!first.canPerformAction(ItemAbility.get("example:adjust"))
                || first.canPerformAction(ItemAbilities.SHEARS_HARVEST)
                || second.canPerformAction(ADJUST) || !second.canPerformAction(ItemAbilities.SHEARS_HARVEST)
                || second.canPerformAction(ItemAbilities.AXE_DIG)
                || !new ItemStack(Item.shears).canPerformAction(ItemAbilities.SHEARS_DIG)
                || !new ItemStack(Item.shears).canPerformAction(ItemAbilities.SHEARS_HARVEST))
            throw new AssertionError("Per-stack tool abilities");
        if (tool.getMaxDamage(net.minecraft.EnumQuality.average) != 500 || tool.getItemStackLimit(0, 0) != 1
                || !"example:shared".equals(tool.getIconString())) throw new AssertionError("Durability or texture");
        var batch = Highway.batch();
        var shared = Identifier.parse("example:shared");
        var internal = batch.blockOnly(Highway.blockKey(shared), CopperOre::new);
        var independent = batch.item(Highway.itemKey(shared), DefaultItem::new);
        var zinc = batch.item(Identifier.parse("example:zinc"), Zinc::new);
        var tin = batch.item(Identifier.parse("example:tin"), Tin::new);
        var coal = batch.item(Identifier.parse("example:coal"), Coal::new);
        var salt = batch.block(Highway.blockKey(Identifier.parse("example:salt")), CopperOre::new, SaltItem::new);
        batch.register();
        if (ITEM.getValueOrThrow(key) != chip || !ITEM.getResourceKeyOrThrow(chip).equals(key)
                || BLOCK.getValueOrThrow(ORE) != COPPER_ORE || Highway.getBlockItem(COPPER_ORE).orElseThrow() != form
                || Highway.getBlockItem(internal.get()).isPresent()
                || !(Highway.getBlockItem(salt.get()).orElseThrow() instanceof SaltItem)) {
            throw new AssertionError("Typed registration or block item lookup");
        }
        if (BLOCK.getValue(shared) != internal.get() || ITEM.getValue(shared) != independent.get()
                || !internal.get().initialized || Item.itemsList[internal.get().blockID] != null
                || internal.get().createStackedBlock(0) != null) throw new AssertionError("Independent forms");
        if (!(ITEM.getValue(BLOCK.getKey(salt.get())) instanceof SaltItem)
                || ITEM.getValue(Identifier.parse("example:coal")) != coal.get()
                || ITEM.getValue(Identifier.parse("example:tin")) != tin.get()
                || ITEM.getValue(Identifier.parse("example:zinc")) != zinc.get()) {
            throw new AssertionError("Wrong batch or paired item");
        }
        System.out.println("Highway external mod verified");
    }

    static final class CopperOre extends Block implements EntityBlock {
        static final net.neoforged.neoforge.model.data.ModelProperty<Boolean> ACTIVE =
                new net.neoforged.neoforge.model.data.ModelProperty<>();

        @Override public BlockState getModelState(BlockState state, net.neoforged.neoforge.model.data.ModelData data,
                                                   net.minecraft.EnumFace face) {
            return Boolean.TRUE.equals(data.get(ACTIVE)) ? state.setValue(LIT, true) : state;
        }

        @Override public int dropBlockAsEntityItem(net.minecraft.BlockBreakInfo info) {
            if (info.world == null) return 17;
            return super.dropBlockAsEntityItem(info);
        }

        private static final net.minecraft.world.level.block.state.properties.BooleanProperty POWERED =
                net.minecraft.world.level.block.state.properties.BooleanProperty.create("powered");
        private static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT =
                net.minecraft.world.level.block.state.properties.BooleanProperty.create("lit");
        boolean initialized;

        @Override public String getTextureName() { return super.getTextureName(); }

        @Override public BlockState getToolModifiedState(BlockState state, ToolUseContext context,
                                                           ItemAbility action, boolean simulate) {
            return action == ADJUST ? state.cycle(LIT)
                    : super.getToolModifiedState(state, context, action, simulate);
        }

        CopperOre() {
            super(BlockBehaviour.Properties.of().material(Material.stone)
                    .strength(3.0F, 5.0F).lightLevel(10).randomTicks().stateProperties(POWERED)
                    .extendedStateProperties(LIT));
        }

        @Override
        protected void initializeBlock() {
            if (initialized) throw new AssertionError("Repeated block initialization");
            if (getBlockHardness(0) != 3 || getExplosionResistance(null) != 5
                    || Block.lightValue[blockID] != 10 || !getTickRandomly()) {
                throw new AssertionError("Block properties must be visible during initialization");
            }
            initialized = true;
            var stateAccess = (net.minecraft.world.level.block.state.BlockStateAccess) (Object) this;
            if (stateAccess.defaultBlockState().getValue(POWERED)) throw new AssertionError("Incorrect default block state");
            stateAccess.registerDefaultState(stateAccess.defaultBlockState().setValue(POWERED, true));
            if (!stateAccess.defaultBlockState().getValue(POWERED)) throw new AssertionError("Default state registration");
        }
    }

    private static final class SaltItem extends ItemBlock {
        SaltItem(CopperOre block, Item.Properties properties) {
            super(block, properties);
        }

        SaltItem(CopperOre block) {
            super(block);
        }
    }

    private static final class Tool extends Item implements net.minecraft.IDamageableItem {

        @Override public int getEnchantmentLevel(ItemInstance stack, net.minecraft.core.Holder<Enchantment> enchantment) {
            int stored = super.getEnchantmentLevel(stack, enchantment);
            return enchantment.value() instanceof SampleEnchantment && stack.getOrDefault(MAINTENANCE, false) ? stored + 1 : stored;
        }
        @Override public ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
            var levels = new ItemEnchantments.Mutable(super.getAllEnchantments(stack, lookup));
            var sample = lookup.getOrThrow(ResourceKey.create(lookup.key(), Identifier.parse("example:new_enchant")));
            levels.set(sample, getEnchantmentLevel(stack, sample));
            return levels.toImmutable();
        }
        @Override public int applyEnchantments(ItemStack stack, Enchantment enchantment, int level) {
            return stack.getOrDefault(MAINTENANCE, false) ? 0 : level;
        }
        @Override public boolean canFitInsideContainerItems(ItemStack stack) { return false; }
        @Override public boolean isCombineRepairable(ItemStack stack) { return !stack.getOrDefault(MAINTENANCE, false); }
        @Override public int getRepairCost(ItemStack stack) { return stack.getOrDefault(MAINTENANCE, false) ? 3 : 1; }

        @Override
        public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
            if (!stack.getOrDefault(MAINTENANCE, false)) return ItemAttributeModifiers.EMPTY;
            return ItemAttributeModifiers.builder()
                    .add(RESISTANCE, Identifier.parse("example:tool_guard"), 2,
                            ItemAttributeModifiers.Operation.ADD_VALUE, EquipmentSlot.MAINHAND)
                    .build();
        }

        @Override public boolean canPerformAction(ItemInstance stack, ItemAbility action) {
            boolean maintenance = stack.getOrDefault(MAINTENANCE, false);
            if (action == ADJUST) return maintenance;
            if (action == ItemAbilities.SHEARS_HARVEST) return !maintenance;
            return super.canPerformAction(stack, action);
        }

        @Override public ToolUseResult useOn(ToolUseContext context) {
            return context.tryModifyBlock(ADJUST, 1);
        }

        @Override public boolean onItemRightClick(net.minecraft.EntityPlayer player, float partial, boolean ctrl) {
            if (!player.isSneaking() || player.getSelectedObject(partial, false) != null)
                return super.onItemRightClick(player, partial, ctrl);
            var stack = player.getHeldItemStack();
            if (player.onServer()) stack.set(MAINTENANCE, !stack.getOrDefault(MAINTENANCE, false));
            return true;
        }

        Tool() { super(new Item.Properties().durability(500).texture(Identifier.parse("example:shared"))); }
        @Override public int getNumComponentsForDurability() { return 1; }
        @Override public int getRepairCost() { return 1; }
        @Override public String getIconString() { return super.getIconString(); }
    }

    private static final class DefaultItem extends Item {
        DefaultItem() { super(new Item.Properties()); }
        @Override public String getIconString() { return super.getIconString(); }
    }

    private static final class Ingot extends Item {
        @Override public String getIconString() { return super.getIconString(); }

        Ingot() { super("copper_ingot", 1); }
    }

    private static final class Coal extends Item {
        Coal() { super("coal"); }
    }

    private static final class Tin extends Item {
        Tin() { super(Material.stone, "tin"); }
    }

    private static final class Zinc extends Item {
        Zinc() { super(new Material[]{Material.stone}, "zinc"); }
    }

    record CoolBiome(net.minecraft.core.HolderSet<net.minecraft.world.level.biome.Biome> biomes)
            implements net.neoforged.neoforge.common.world.BiomeModifier {
        static final com.mojang.serialization.MapCodec<CoolBiome> CODEC =
                net.minecraft.world.level.biome.Biome.LIST_CODEC.fieldOf("biomes").xmap(CoolBiome::new, CoolBiome::biomes);

        @Override public com.mojang.serialization.MapCodec<CoolBiome> codec() { return CODEC; }

        @Override public void modify(net.minecraft.core.RegistryAccess access,
                                     net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome,
                                     Phase phase, net.neoforged.neoforge.common.world.ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            if (phase == Phase.MODIFY && biomes.contains(biome)) {
                var climate = builder.getClimateSettings();
                climate.setTemperature(climate.getTemperature() - 0.25F);
            }
        }
    }

    record WholeStructure(net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures)
            implements net.neoforged.neoforge.common.world.StructureModifier {
        static final com.mojang.serialization.MapCodec<WholeStructure> CODEC =
                net.minecraft.core.registries.codec.RegistryCodecs.holderSet(net.minecraft.core.registries.Registries.STRUCTURE)
                        .fieldOf("structures").xmap(WholeStructure::new, WholeStructure::structures);

        public com.mojang.serialization.MapCodec<WholeStructure> codec() { return CODEC; }

        public void modify(net.minecraft.core.RegistryAccess access,
                           net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure> structure,
                           Phase phase, net.neoforged.neoforge.common.world.ModifiableStructureInfo.StructureInfo.Builder builder) {
            if (!structures.contains(structure)) return;
            var overrides = builder.getStructureSettings().getSpawnOverrides(MobCategory.CREATURE);
            switch (phase) {
                case BEFORE_EVERYTHING, ADD -> {
                    if (overrides != null) throw new AssertionError("Unexpected initial spawn override");
                }
                case REMOVE -> {
                    if (overrides == null || overrides.getSpawns().size() != 1) throw new AssertionError("Missing ADD");
                }
                case MODIFY -> overrides.setBoundingBox(
                        net.minecraft.world.level.levelgen.structure.StructureSpawnOverride.BoundingBoxType.STRUCTURE);
                case AFTER_EVERYTHING -> {
                    if (overrides.getBoundingBox() != net.minecraft.world.level.levelgen.structure.StructureSpawnOverride.BoundingBoxType.STRUCTURE)
                        throw new AssertionError("Missing MODIFY");
                }
            }
        }
    }

    static final class AppendItemLootModifier extends net.neoforged.neoforge.common.loot.LootModifier {
        static final com.mojang.serialization.MapCodec<AppendItemLootModifier> CODEC =
                com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> codecStart(i).and(i.group(
                        Identifier.CODEC.fieldOf("item").forGetter(m -> m.item),
                        com.mojang.serialization.Codec.INT.optionalFieldOf("count", 1).forGetter(m -> m.count)
                )).apply(i, AppendItemLootModifier::new));

        private final Identifier item;
        private final int count;

        AppendItemLootModifier(java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.level.storage.loot.predicates.LootItemCondition>> condition, int priority,
                               Identifier item, int count) {
            super(condition, priority);
            this.item = item;
            this.count = count;
        }

        @Override
        protected it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> doApply(
                it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> generatedLoot,
                net.minecraft.world.level.storage.loot.LootContext context) {
            generatedLoot.add(new ItemStack(ITEM.getValueOrThrow(item), count));
            return generatedLoot;
        }

        @Override
        public com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier> codec() {
            return CODEC;
        }
    }

    private static void verifyConsumables(Item chip) {
        var potionStack = new ItemStack(Item.potion);
        var effect = new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.SPEED, 100, 1, false, true, true);
        potionStack.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(
                java.util.Optional.empty(), java.util.Optional.of(0x456789), java.util.List.of(effect), java.util.Optional.empty()));
        if (Item.potion.getEffects(potionStack).size() != 1 || Item.potion.getColorFromItemStack(potionStack, 0) != 0x456789)
            throw new AssertionError("Native potion access");
        var written = new ItemStack(Item.writtenBook);
        written.set(DataComponents.WRITTEN_BOOK_CONTENT, new net.minecraft.world.item.component.WrittenBookContent(
                net.minecraft.server.network.Filterable.passThrough("Title"), "Author", 1,
                java.util.List.of(net.minecraft.server.network.Filterable.passThrough(net.minecraft.network.chat.Component.literal("Page"))), false));
        if (!net.minecraft.ItemEditableBook.validBookTagContents(written.stackTagCompound))
            throw new AssertionError("Invalid native book");
        var map = new ItemStack(Item.map, 1, 42);
        if (map.get(DataComponents.MAP_ID).id() != 42) throw new AssertionError("Native map id");
        var brewed = new ItemStack(Item.potion, 1, 8194);
        if (!brewed.get(DataComponents.POTION_CONTENTS).isBase(8194)) throw new AssertionError("Native formula");
        if (brewed.stackTagCompound != null && brewed.stackTagCompound.hasKey("HighwayPotion"))
            throw new AssertionError("Inherited potion was projected as custom");
        brewed.setItemSubtype(8195);
        if (!brewed.get(DataComponents.POTION_CONTENTS).isBase(8195)) throw new AssertionError("Brewing change");
        var pinned = brewed.copy();
        pinned.set(DataComponents.POTION_CONTENTS, pinned.get(DataComponents.POTION_CONTENTS));
        pinned.remove(DataComponents.COOKING_FUEL);
        pinned.setItemSubtype(8194);
        var stored = ItemStack.loadItemStackFromNBT(pinned.writeToNBT(new NBTTagCompound()));
        try {
            var bytes = new java.io.ByteArrayOutputStream();
            net.minecraft.Packet.writeItemStack(stored, new java.io.DataOutputStream(bytes));
            var restored = net.minecraft.Packet.readItemStack(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(bytes.toByteArray())));
            if (!restored.getComponentsPatch().equals(pinned.getComponentsPatch())
                    || !restored.hasNonDefault(DataComponents.COOKING_FUEL)
                    || !restored.get(DataComponents.POTION_CONTENTS).isBase(8195))
                throw new AssertionError("Explicit variant overrides lost");
            restored.resetComponent(DataComponents.POTION_CONTENTS);
            restored.setItemSubtype(8195);
            restored.applyComponents(DataComponentPatch.builder().set(MiteDataComponents.SUBTYPE, 8194).build());
            if (!restored.get(DataComponents.POTION_CONTENTS).isBase(8194)
                    || restored.hasNonDefault(DataComponents.POTION_CONTENTS)
                    || !brewed.get(DataComponents.POTION_CONTENTS).isBase(8195))
                throw new AssertionError("Variant inheritance or copy isolation");
            var previous = restored.getComponentsPatch();
            try {
                restored.applyComponents(DataComponentPatch.builder().set(MiteDataComponents.SUBTYPE, 8195)
                        .set(DataComponents.MAX_STACK_SIZE, 0).build());
                throw new AssertionError("Invalid variant patch accepted");
            } catch (IllegalArgumentException expected) {
                if (restored.getItemSubtype() != 8194 || !restored.getComponentsPatch().equals(previous)
                        || !restored.getPrototype().get(DataComponents.POTION_CONTENTS).isBase(8194))
                    throw new AssertionError("Invalid variant patch changed the stack");
            }
            restored.restoreComponents(DataComponentPatch.EMPTY);
            if (restored.getItemSubtype() != 0 || !restored.get(DataComponents.POTION_CONTENTS).isBase(0)
                    || !restored.isComponentsPatchEmpty()) throw new AssertionError("Variant restore");
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
        map.set(DataComponents.MAP_DECORATIONS, new net.minecraft.world.item.component.MapDecorations(
                java.util.Map.of("home", new net.minecraft.world.item.component.MapDecorations.Entry(Identifier.parse("minecraft:frame"), -3.5, 12, 45))));
        for (var special : java.util.List.of(potionStack, written, map, brewed)) {
            var loaded = ItemStack.loadItemStackFromNBT(special.writeToNBT(new NBTTagCompound()));
            if (!loaded.getComponentsPatch().equals(special.getComponentsPatch()))
                throw new AssertionError("Special item roundtrip " + special.getItem());
        }

        var stack = new ItemStack(chip);
        var star = new net.minecraft.world.item.component.FireworkExplosion(
                net.minecraft.world.item.component.FireworkExplosion.Shape.STAR, java.util.List.of(0x334455), java.util.List.of(0x556677), true, true);
        stack.set(DataComponents.FIREWORKS, new net.minecraft.world.item.component.Fireworks(1, java.util.List.of(star)));
        stack.set(DataComponents.FOOD, new DataComponents.Food(3, 4, true));
        stack.set(DataComponents.CONSUMABLE, new net.minecraft.world.item.component.Consumable(.85f, net.minecraft.world.item.ItemUseAnimation.DRINK));
        var remaining = new ItemStack(Item.stick, 2);
        remaining.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Returned"));
        stack.set(DataComponents.USE_REMAINDER, new net.minecraft.world.item.component.UseRemainder(remaining));
        stack.set(DataComponents.USE_COOLDOWN, new net.minecraft.world.item.component.UseCooldown(2));
        stack.set(MiteDataComponents.NUTRITION, new DataComponents.Nutrients(1,2,3,4,5));
        stack.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(
                java.util.List.of(new ItemStack(Item.stick, 3))));
        stack.stackTagCompound.getCompoundTag("Fireworks").setByte("Flight", (byte)2);
        var copy = ItemStack.loadItemStackFromNBT(stack.writeToNBT(new NBTTagCompound()));
        if (!copy.isIngestable() || !copy.isAlwaysEdible() || copy.getMaxItemUseDuration() != 17
                || copy.get(DataComponents.FIREWORKS).flightDuration() != 2
                || !copy.get(DataComponents.FIREWORKS).explosions().equals(java.util.List.of(star))
                || !ItemStack.areItemStacksEqual(remaining, copy.get(DataComponents.USE_REMAINDER).create())
                || copy.get(DataComponents.CONTAINER).copyStackInSlot(0).stackSize != 3
                || !copy.getComponentsPatch().equals(stack.getComponentsPatch()))
            throw new AssertionError("Consumable persistence");
        var predicateCodec = net.minecraft.advancements.predicates.DataComponentMatchers.CODEC.codec();
        var rules = predicateCodec.parse(com.mojang.serialization.JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("""
            {"components":{"minecraft:use_cooldown":{"seconds":2},
                           "minecraft:use_remainder":{"id":"minecraft:stick","count":2,"components":{"minecraft:custom_name":"Returned"}},
                           "minecraft:consumable":{"animation":"drink","consume_seconds":0.85}},
             "predicates":{"minecraft:fireworks":{"flight_duration":2,"explosions":{"contains":[{"shape":"star","has_trail":true}]}}}}
            """)).getOrThrow();
        if (!rules.test(copy) || !net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(rules, chip).test(copy))
            throw new AssertionError("Typed component ingredient");
        var altered = copy.copy();
        altered.remove(DataComponents.USE_REMAINDER);
        if (rules.test(altered) || !rules.test(copy)) throw new AssertionError("Missing remainder matched");

        try {
            var bytes = new java.io.ByteArrayOutputStream();
            net.minecraft.Packet.writeItemStack(stack, new java.io.DataOutputStream(bytes));
            var received = net.minecraft.Packet.readItemStack(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(bytes.toByteArray())));
            if (!received.getComponentsPatch().equals(stack.getComponentsPatch()))
                throw new AssertionError("Consumable sync");
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }

    private static void verifyPresentation(Item chip) {
        var stack = new ItemStack(chip);
        var hidden = new DataComponents.TooltipDisplay(false, java.util.List.of(Identifier.parse("minecraft:lore")));
        stack.applyComponents(DataComponentPatch.builder()
                .set(DataComponents.LORE, new DataComponents.ItemLore(java.util.List.of(net.minecraft.network.chat.Component.literal("first"))))
                .set(DataComponents.RARITY, net.minecraft.EnumRarity.epic)
                .set(DataComponents.TOOLTIP_DISPLAY, hidden)
                .set(DataComponents.TOOLTIP_STYLE, Identifier.parse("example:textures/gui/card.png"))
                .set(DataComponents.ITEM_MODEL, ITEM.getKey(chip))
                .set(DataComponents.CUSTOM_MODEL_DATA, new DataComponents.CustomModelData(
                        java.util.List.of(2.5f), java.util.List.of(true), java.util.List.of("gold"), java.util.List.of(0xabcdef)))
                .build());
        stack.stackTagCompound.getCompoundTag("display").getTagList("Lore")
                .appendTag(new net.minecraft.NBTTagString("", "second"));
        var saved = stack.writeToNBT(new NBTTagCompound());
        var copy = ItemStack.loadItemStackFromNBT(saved);
        if (copy.getRarity() != net.minecraft.EnumRarity.epic || hidden.shows(DataComponents.LORE)
                || !hidden.shows(DataComponents.DAMAGE) || !copy.getComponentsPatch().equals(stack.getComponentsPatch())
                || !copy.get(DataComponents.LORE).lines().stream().map(net.minecraft.network.chat.Component::getString).toList().equals(java.util.List.of("first", "second")))
            throw new AssertionError("Presentation persistence");
        try {
            var bytes = new java.io.ByteArrayOutputStream();
            net.minecraft.Packet.writeItemStack(copy, new java.io.DataOutputStream(bytes));
            var received = net.minecraft.Packet.readItemStack(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(bytes.toByteArray())));
            if (!received.getComponentsPatch().equals(stack.getComponentsPatch()))
                throw new AssertionError("Presentation sync");
            received.set(DataComponents.TOOLTIP_DISPLAY, new DataComponents.TooltipDisplay(true, java.util.List.of()));
            if (!received.getTooltip(null, false, null).isEmpty()) throw new AssertionError("Hidden tooltip");
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }
}

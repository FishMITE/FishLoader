package net.neoforged.neoforge.common.extensions;

import static net.minecraft.core.component.DataComponents.*;

import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.enchantment.EnchantmentDefinition;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.common.*;
import static net.neoforged.neoforge.common.ItemAbilities.*;
import static net.minecraft.world.item.MiteItemAbilities.*;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public interface IItemExtension {
    /** R196 reads the actual held stack for hook material, damage and drops. */
    default boolean useFishingRod(EntityPlayer player,float partial,boolean ctrl) {
        var held = player.getHeldItemStack();
        if (held == null || held.getItem() != this || !canPerformAction(held,FISHING_ROD_CAST)) return false;
        return Item.fishingRodIron.onItemRightClick(player,partial,ctrl);
    }

    default Material getFishingHookMaterial(ItemStack stack) {
        return this instanceof ItemFishingRod rod ? rod.getHookMaterial() : Material.iron;
    }
    /** The projectile and recovered item for this ammunition. */
    default ItemArrow getArrowProjectile(ItemStack stack) {
        return this instanceof ItemArrow arrow ? arrow : Item.arrowFlint;
    }

    default boolean useBow(EntityPlayer player, float partial, boolean ctrl) {
        ItemStack stack = player.getHeldItemStack();
        return stack != null && stack.getItem() == this && canPerformAction(stack, BOW_SHOOT)
                && Item.bow.onItemRightClick(player, partial, ctrl);
    }

    default void releaseBow(ItemStack stack, World world, EntityPlayer player, int remaining) {
        if (stack.getItem() == this && canPerformAction(stack, BOW_SHOOT))
            Item.bow.onPlayerStoppedUsing(stack, world, player, remaining);
    }

    default boolean isAnvilIngredient(ItemStack stack) { return false; }
    default ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) { return ItemAttributeModifiers.EMPTY; }
    default boolean canEquip(ItemStack stack, EquipmentSlot slot, EntityLivingBase entity) {
        return slot == EquipmentSlot.MAINHAND || EntityLiving.getEquipmentPosition(stack) == slot.index();
    }

    default boolean canPerformAction(ItemInstance stack, ItemAbility action) {
        if (this instanceof ItemFlintAndSteel) return DEFAULT_FLINT_ACTIONS.contains(action);
        if (this instanceof ItemFireball) return DEFAULT_FIRECHARGE_ACTIONS.contains(action);
        if (this instanceof ItemShears) return DEFAULT_SHEARS_ACTIONS.contains(action);
        return action == BOW_SHOOT && this instanceof ItemBow
                || action == ARROW_AMMO && this instanceof ItemArrow
                || action == FISHING_ROD_CAST && this instanceof ItemFishingRod
                || DEFAULT_AXE_ACTIONS.contains(action) && this instanceof ItemAxe
                || DEFAULT_PICKAXE_ACTIONS.contains(action) && this instanceof ItemPickaxe
                || DEFAULT_SHOVEL_ACTIONS.contains(action) && this instanceof ItemShovel
                || DEFAULT_HOE_ACTIONS.contains(action) && (this instanceof ItemHoe || this instanceof ItemMattock)
                || DEFAULT_SWORD_ACTIONS.contains(action) && this instanceof ItemSword;
    }

    default ToolUseResult useOn(ToolUseContext context) {
        var stack = context.getItemInHand();
        if (canPerformAction(stack,FIRESTARTER_LIGHT)) {
            var result = context.tryModifyBlock(FIRESTARTER_LIGHT, this instanceof ItemFireball ? 0 : 1);
            if (result == ToolUseResult.SUCCESS) {
                var player = context.getPlayer();
                if (context.getLevel().isRemote) player.swingArm();
                else {
                    if (this instanceof ItemFireball && !player.inCreativeMode()) player.convertOneOfHeldItem(null);
                    context.getLevel().playSoundAtEntity(player,"fire.ignite",1F,1F);
                }
            }
            return result;
        }
        if (canPerformAction(stack,HOE_DIG)) return context.tryModifyBlock(HOE_DIG,50);
        if (canPerformAction(stack,SHOVEL_DOUSE)) return context.tryModifyBlock(SHOVEL_DOUSE,1);
        if (canPerformAction(stack,SHEARS_TRIM)) return context.tryModifyBlock(SHEARS_TRIM,1);
        return ToolUseResult.PASS;
    }

    default ToolUseResult onItemUseFirst(ItemStack stack, ToolUseContext context) {
        return ToolUseResult.PASS;
    }

    default boolean doesSneakBypassUse(ItemStack stack, World level, BlockPos pos, EntityPlayer player) {
        return false;
    }

    default boolean onLeftClickEntity(ItemStack stack, EntityPlayer player, Entity target) {
        return false;
    }

    default boolean onDroppedByPlayer(ItemStack stack, EntityPlayer player) {
        return true;
    }

    default boolean onEntitySwing(ItemStack stack, EntityLivingBase entity, InteractionHand hand) {
        return false;
    }

    /** Called on the server after the use tick event and before the countdown. */
    default void onUseTick(World level, EntityLivingBase user, ItemStack stack, int remaining) {}

    /** Return true for a successful release that neither consumes a unit nor fires a native arrow. */
    default boolean didReleaseUsing(ItemStack before, ItemStack current, EntityPlayer player, int remaining) {
        return false;
    }

    default void onStopUsing(ItemStack stack, EntityLivingBase entity, int remaining) {
    }

    default boolean canContinueUsing(ItemStack stack, ItemStack next) {
        return next != null && stack.getItem() == next.getItem() && stack.getItemSubtype() == next.getItemSubtype();
    }

    default boolean shouldCauseBlockBreakReset(ItemStack stack, ItemStack next) {
        return !canContinueUsing(stack, next) || !ItemStack.areItemStackTagsEqual(stack, next);
    }

    default boolean shouldCauseReequipAnimation(ItemStack stack, ItemStack next, boolean slotChanged) {
        return slotChanged || !ItemStack.areItemStacksEqual(stack, next);
    }

    default int getEntityLifespan(ItemStack stack, World level) {
        return org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps.lifetime(stack);
    }

    default boolean onEntityItemUpdate(ItemStack stack, EntityItem entity) {
        return false;
    }

    default boolean canBeHurtBy(ItemStack stack, DamageSource source) {
        return ((Item)this).isHarmedBy(source);
    }

    default String getCreatorModId(ItemStack stack) {
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? null : key.getNamespace();
    }

    default ItemStackTemplate getCraftingRemainder(ItemInstance instance) {
        return ((Item)this).getCraftingRemainder();
    }

    default boolean hasCustomEntity(ItemStack stack) {
        return false;
    }

    default Entity createEntity(World level, Entity original, ItemStack stack) {
        return null;
    }

    default void onDestroyed(EntityItem entity, DamageSource source) {}

    default int getMaxStackSize(ItemStack stack) {
        Item item = (Item)this;
        Integer limit = stack.get(MAX_STACK_SIZE);
        if (limit != null && (stack.hasNonDefault(MAX_STACK_SIZE)
                || !org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.inheritsVariant(item, MAX_STACK_SIZE)))
            return limit;
        return item.getItemStackLimit(stack.getItemSubtype(), stack.getItemDamage());
    }

    int getMaxDamage(ItemStack stack);
    default boolean isDamageable(ItemStack stack) {
        if (!((Item)this).getComponents().has(MAX_STACK_SIZE)) return ((Item)this).isDamageable();
        return stack.has(MAX_DAMAGE) && stack.has(DAMAGE);
    }
    default boolean isDamaged(ItemStack stack) { return isDamageable(stack) && getDamage(stack) > 0; }
    default int getDamage(ItemStack stack) {
        return ((org.moddedmite.fishloader.builtin.highway.game.item.StackDamage)(Object)stack).highway$damage();
    }
    default void setDamage(ItemStack stack, int damage) {
        ((org.moddedmite.fishloader.builtin.highway.game.item.StackDamage)(Object)stack).highway$damage(damage);
    }
    default int damageItem(ItemStack stack, int amount, EntityLivingBase owner, DamageSource source) { return amount; }

    default boolean supportsEnchantment(ItemStack stack, EnchantmentDefinition enchantment) {
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var key = registry.getKey(stack.getItem());
        return key != null && enchantment.supportedItems().contains(registry.wrapAsHolder(stack.getItem()));
    }

    default boolean isPrimaryItemFor(ItemStack stack, EnchantmentDefinition enchantment) {
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var key = registry.getKey(stack.getItem());
        return key != null && supportsEnchantment(stack, enchantment)
                && enchantment.primaryItems().map(items -> items.contains(registry.wrapAsHolder(stack.getItem()))).orElse(true);
    }

    /** Effective values are queried without changing the serialized enchantments. */
    default int getEnchantmentLevel(ItemInstance stack, Holder<Enchantment> enchantment) {
        return stack.getTagEnchantments().getLevel(enchantment);
    }

    default int getEnchantmentLevel(ItemStack stack, net.minecraft.resources.Identifier id,
                                    EnchantmentDefinition definition, int stored) { return stored; }

    default ItemEnchantments getAllEnchantments(ItemStack stack, RegistryLookup<Enchantment> lookup) {
        return stack.getTagEnchantments();
    }

    default java.util.Map<net.minecraft.resources.Identifier, Integer> getAllEnchantments(
            ItemStack stack, net.minecraft.core.HolderLookup.Provider lookup) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.collectLevels(lookup, stack);
    }

    /** Return zero to reject an upgrade. */
    default int applyEnchantments(ItemStack stack, net.minecraft.resources.Identifier id, int level) { return level; }
    default int applyEnchantments(ItemStack stack, Enchantment enchantment, int level) { return level; }

    default boolean isCombineRepairable(ItemStack stack) {
        return stack.has(REPAIRABLE) ? stack.get(REPAIRABLE).items().size() != 0 : ((Item)this).isRepairable();
    }
    default int getRepairCost(ItemStack stack) {
        Integer cost = stack.get(REPAIR_COST);
        if (this instanceof ItemArmor armor && armor.isChainMail())
            return getChainRepairCost(stack, armor.getRepairCost(false));
        if (cost != null) return cost;
        return ((Item)this).components().has(REPAIR_COST) ? 0 : ((Item)this).getRepairCost();
    }
    default Item getRepairItem(ItemStack stack) { return ((Item)this).getRepairItem(); }
    default Material getMaterialForRepairs(ItemStack stack) {
        var material = stack.get(net.minecraft.core.component.MiteDataComponents.MATERIAL);
        return material != null ? material : ((Item)this).getMaterialForRepairs();
    }

    /** Armor slots follow the main inventory in R196 inventory order. */
    default void clientInventoryTick(ItemStack stack, EntityPlayer player, int slot, boolean selected) {}
    default boolean canFitInsideContainerItems(ItemStack stack) { return true; }
    default boolean isNotReplaceableByPickAction(ItemStack stack, EntityPlayer player) { return stack.isEnchantable(); }
    default boolean isGazeDisguise(ItemStack stack, EntityPlayer player, EntityLivingBase observer) {
        return stack.itemID == Block.pumpkin.blockID;
    }
    default ToolUseResult onEntityInteract(ItemStack stack, EntityPlayer player, Entity target) {
        return ToolUseResult.PASS;
    }
    default boolean canMergeEntities(ItemStack stack, EntityItem self, EntityItem other) { return true; }

    // Pure queries. A missing player, level or furnace denotes a context-free preview.
    default int getToolHarvestLevel(MiteRules.Harvest context, int level) { return level; }
    default boolean isToolEffective(MiteRules.Harvest context, boolean effective) { return effective; }
    default float getToolEfficiency(MiteRules.Harvest context, float speed) { return speed; }
    default int getHarvestWear(ItemStack tool, BlockBreakInfo info, int wear) { return wear; }

    default float getComponentDifficulty(ItemStack stack, float difficulty) { return difficulty; }
    default boolean meetsWorkbenchRequirement(MiteRules.Craft context, Material required, boolean meets) { return meets; }
    default boolean meetsCraftingSkills(MiteRules.Craft context, boolean meets) { return meets; }
    default float getCraftingDifficulty(MiteRules.Craft context, float adjusted) { return adjusted; }
    default int getCraftingTicks(MiteRules.Craft context, int ticks) { return ticks; }
    default int getCraftingExperience(MiteRules.Craft context, int cost) { return cost; }

    default boolean isRepairMaterial(MiteRules.Repair context, boolean allowed) {
        var materials = context.base().get(REPAIRABLE);
        return materials == null ? allowed : materials.isValidRepairItem(context.ingredient());
    }
    default boolean canCombineForRepair(MiteRules.Repair context, boolean allowed) { return allowed; }
    default boolean meetsRepairSkills(MiteRules.Repair context, boolean allowed) { return allowed; }
    default net.minecraft.EnumQuality getRepairQualityLimit(MiteRules.Repair context, net.minecraft.EnumQuality limit) { return limit; }
    default int getRepairAmount(MiteRules.Repair context, int durability) { return durability; }
    default int getChainRepairCost(ItemStack stack, int cost) {
        int override = stack.getOrDefault(REPAIR_COST, 0);
        return override > 0 ? override : cost;
    }
    default ItemStack getRepairResult(MiteRules.Repair context, ItemStack result) { return result; }

    default MiteRules.Food getFoodValues(ItemStack stack, EntityPlayer consumer, MiteRules.Food values) { return values; }
    default boolean canConsume(ItemStack stack, EntityPlayer consumer, boolean allowed) { return allowed; }
    default void onFoodConsumed(ItemStack consumed, EntityPlayer consumer) {}

    default int getFuelDuration(ItemStack stack, BlockFurnace furnace, int ticks) { return ticks; }
    default int getFuelHeat(ItemStack stack, BlockFurnace furnace, int heat) { return heat; }
    default ItemStack getFuelRemainder(ItemStack stack, BlockFurnace furnace, ItemStack remainder) { return remainder; }
    default int getMinimumSmeltingHeat(ItemStack input, int heat) { return heat; }
    default boolean canSmeltIn(ItemStack input, BlockFurnace furnace) { return true; }
    default int getSmeltingTicks(net.minecraft.world.item.crafting.SmeltingContext context, int ticks) { return ticks; }
}
